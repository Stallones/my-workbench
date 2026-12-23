package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.dal.mysql.statistics.ErpOverviewMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ERP 概览统计 Service 实现类
 */
@Service
@Slf4j
public class ErpOverviewServiceImpl implements ErpOverviewService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final String TODO_KEY_PAYROLL_DRAFT = "PAYROLL_DRAFT";
    private static final String TODO_KEY_PAYROLL_DRAFT_EXTRA_GLOBAL = "PAYROLL_DRAFT_EXTRA_GLOBAL";
    private static final String TODO_KEY_AI_GATEWAY_PENDING = "AI_GATEWAY_PENDING";

    private static final List<String> TODO_KEYS = List.of(
            "WORK_LOG_PENDING",
            "PURCHASE_ORDER_UNAUDITED",
            "PURCHASE_IN_UNAUDITED",
            "PURCHASE_RETURN_UNAUDITED",
            "OWNER_SUPPLIED_IN_UNAUDITED",
            "OWNER_RETURN_UNAUDITED",
            "DAILY_MEASURE_DRAFT",
            "CHANGE_ORDER_DRAFT",
            "MEASUREMENT_PENDING",
            "MACHINE_SHIFT_DRAFT",
            "WORKER_DISABLED",
            "REIMBURSE_PENDING",
            TODO_KEY_PAYROLL_DRAFT,
            "MACHINE_SETTLEMENT_DRAFT",
            "PAYMENT_PENDING",
            TODO_KEY_AI_GATEWAY_PENDING
    );

    @Resource
    private ErpOverviewMapper overviewMapper;

    @Autowired(required = false)
    private AdminUserService adminUserService;

    @Value("${yudao.mcp.gateway-username:ai-gateway}")
    private String gatewayUsername = "ai-gateway";

    @Override
    public ErpOverviewRespVO getOverview(Long projectId) {
        return getOverview(projectId, LocalDate.now());
    }

    ErpOverviewRespVO getOverview(Long projectId, LocalDate today) {
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate nextMonthStart = monthStart.plusMonths(1);
        LocalDate trendStart = today.minusDays(6);

        ErpOverviewRespVO resp = new ErpOverviewRespVO();
        resp.setToday(today.format(DATE_FMT));
        resp.setProjectId(projectId);
        resp.setKpi(buildKpi(projectId, today, monthStart, nextMonthStart));
        resp.setTodos(buildTodos(projectId));
        resp.setAttendanceTrend(buildAttendanceTrend(trendStart, today, projectId));
        resp.setProjects(buildProjects(today, monthStart, nextMonthStart));
        resp.setStock(buildStock(projectId));
        return resp;
    }

    private ErpOverviewRespVO.Kpi buildKpi(Long projectId, LocalDate today,
                                           LocalDate monthStart, LocalDate nextMonthStart) {
        Map<String, Long> projectStatusCounts = toCountMap(overviewMapper.selectProjectCountByStatus());
        long projectTotal = projectStatusCounts.values().stream().mapToLong(Long::longValue).sum();

        ErpOverviewMapper.PurchaseSummaryDTO purchaseSummary = overviewMapper.selectMonthPurchaseInSummary(
                LocalDateTime.of(monthStart, java.time.LocalTime.MIN),
                LocalDateTime.of(nextMonthStart, java.time.LocalTime.MIN),
                projectId);

        ErpOverviewRespVO.Kpi kpi = new ErpOverviewRespVO.Kpi();
        kpi.setProjectTotal(projectTotal);
        kpi.setProjectActive(projectStatusCounts.getOrDefault("10", 0L));
        kpi.setProjectNotStarted(projectStatusCounts.getOrDefault("0", 0L));
        kpi.setWorkerActive(Objects.requireNonNullElse(overviewMapper.selectActiveWorkerCount(), 0L));
        kpi.setTodayAttendance(Objects.requireNonNullElse(overviewMapper.selectTodayAttendance(today, projectId), 0));
        kpi.setMonthPurchaseInCount(purchaseSummary != null && purchaseSummary.getCount() != null
                ? purchaseSummary.getCount() : 0L);
        kpi.setMonthPurchaseInAmount(purchaseSummary != null && purchaseSummary.getTotalAmount() != null
                ? purchaseSummary.getTotalAmount() : BigDecimal.ZERO);
        kpi.setMonthShiftDays(Objects.requireNonNullElse(
                overviewMapper.selectMonthShiftDays(monthStart, nextMonthStart, projectId), BigDecimal.ZERO));
        kpi.setMonthDailyMeasureAmount(Objects.requireNonNullElse(
                overviewMapper.selectMonthDailyMeasureAmount(monthStart, nextMonthStart, projectId), BigDecimal.ZERO));
        return kpi;
    }

    private List<ErpOverviewRespVO.TodoItem> buildTodos(Long projectId) {
        Map<String, Long> todoMap = toCountMap(overviewMapper.selectTodoCounts(projectId));
        long aiGatewayPending = resolveAiGatewayPendingCount(projectId);
        List<ErpOverviewRespVO.TodoItem> items = new ArrayList<>(TODO_KEYS.size());
        for (String key : TODO_KEYS) {
            ErpOverviewRespVO.TodoItem item = new ErpOverviewRespVO.TodoItem();
            item.setKey(key);
            if (TODO_KEY_AI_GATEWAY_PENDING.equals(key)) {
                item.setCount(aiGatewayPending);
            } else {
                item.setCount(todoMap.getOrDefault(key, 0L));
            }
            if (TODO_KEY_PAYROLL_DRAFT.equals(key) && projectId != null) {
                item.setExtraGlobalCount(todoMap.getOrDefault(TODO_KEY_PAYROLL_DRAFT_EXTRA_GLOBAL, 0L));
            }
            items.add(item);
        }
        return items;
    }

    private long resolveAiGatewayPendingCount(Long projectId) {
        String gatewayUserId = resolveGatewayUserId();
        if (gatewayUserId == null) {
            return 0L;
        }
        return Objects.requireNonNullElse(overviewMapper.selectAiGatewayPendingCount(gatewayUserId, projectId), 0L);
    }

    private String resolveGatewayUserId() {
        if (adminUserService == null || gatewayUsername == null || gatewayUsername.isBlank()) {
            log.warn("[ErpOverviewServiceImpl] 无法解析 AI 网关账号（adminUserService 或 gatewayUsername 不可用），AI_GATEWAY_PENDING 返回 0");
            return null;
        }
        String username = gatewayUsername.trim();
        AdminUserDO user = adminUserService.getUserByUsername(username);
        if (user == null || user.getId() == null || !CommonStatusEnum.isEnable(user.getStatus())) {
            log.warn("[ErpOverviewServiceImpl] AI 网关账号({})不存在或未启用，AI_GATEWAY_PENDING 返回 0", username);
            return null;
        }
        return String.valueOf(user.getId());
    }

    private List<ErpOverviewRespVO.AttendanceTrendItem> buildAttendanceTrend(
            LocalDate startDate, LocalDate endDate, Long projectId) {
        List<ErpOverviewMapper.DateCountDTO> rows = overviewMapper.selectAttendanceTrend(startDate, endDate, projectId);
        Map<LocalDate, Integer> dateMap = new HashMap<>();
        if (rows != null) {
            for (ErpOverviewMapper.DateCountDTO row : rows) {
                if (row.getBizDate() != null) {
                    dateMap.put(row.getBizDate(), Objects.requireNonNullElse(row.getHeadcount(), 0));
                }
            }
        }
        List<ErpOverviewRespVO.AttendanceTrendItem> trend = new ArrayList<>(7);
        for (LocalDate cursor = startDate; !cursor.isAfter(endDate); cursor = cursor.plusDays(1)) {
            ErpOverviewRespVO.AttendanceTrendItem item = new ErpOverviewRespVO.AttendanceTrendItem();
            item.setDate(cursor.format(DATE_FMT));
            item.setHeadcount(dateMap.getOrDefault(cursor, 0));
            trend.add(item);
        }
        return trend;
    }

    private List<ErpOverviewRespVO.ProjectItem> buildProjects(
            LocalDate today, LocalDate monthStart, LocalDate nextMonthStart) {
        List<ErpOverviewMapper.ProjectRowDTO> rows = overviewMapper.selectActiveProjects(today, monthStart, nextMonthStart);
        List<ErpOverviewRespVO.ProjectItem> items = new ArrayList<>();
        if (rows != null) {
            for (ErpOverviewMapper.ProjectRowDTO row : rows) {
                ErpOverviewRespVO.ProjectItem item = new ErpOverviewRespVO.ProjectItem();
                item.setId(row.getId());
                item.setName(row.getName());
                item.setStatus(row.getStatus());
                item.setStartDate(row.getStartDate() != null ? row.getStartDate().format(DATE_FMT) : null);
                item.setTodayAttendance(Objects.requireNonNullElse(row.getTodayAttendance(), 0));
                item.setMonthDailyMeasureAmount(Objects.requireNonNullElse(row.getMonthDailyMeasureAmount(), BigDecimal.ZERO));
                item.setPendingCount(Objects.requireNonNullElse(row.getPendingCount(), 0L));
                items.add(item);
            }
        }
        return items;
    }

    private ErpOverviewRespVO.StockSummary buildStock(Long projectId) {
        Map<String, Long> stockMap = toCountMap(overviewMapper.selectStockItemCounts(projectId));
        ErpOverviewRespVO.StockSummary stock = new ErpOverviewRespVO.StockSummary();
        stock.setOwnerAItemCount(stockMap.getOrDefault("A", 0L));
        stock.setOwnerBItemCount(stockMap.getOrDefault("B", 0L));
        return stock;
    }

    private Map<String, Long> toCountMap(List<ErpOverviewMapper.KeyCountDTO> rows) {
        Map<String, Long> map = new HashMap<>();
        if (rows != null) {
            for (ErpOverviewMapper.KeyCountDTO row : rows) {
                if (row.getBizKey() != null) {
                    map.put(row.getBizKey(), Objects.requireNonNullElse(row.getCount(), 0L));
                }
            }
        }
        return map;
    }

}
