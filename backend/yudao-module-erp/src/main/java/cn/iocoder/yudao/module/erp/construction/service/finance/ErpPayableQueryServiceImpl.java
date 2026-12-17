package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableUnpaidListReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyKey;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.CounterpartyResolver;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSource;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableSourceRegistry;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PendingPaymentReservation;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.PAYABLE_STATUS_PAID;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.nullToZero;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * erp 统一应付台账查询 Service 实现类
 *
 * 不建物理应付表，实时聚合采购入库、采购退货、工资单、报销单、机械台班与历史机械月结；
 * 跨项目工资/报销/机械月结按源单明细项目净额占比估算，并在 VO 标注 projectAllocationEstimated=true。
 */
@Service
@Validated
public class ErpPayableQueryServiceImpl implements ErpPayableQueryService {

    private static final String STAGE_PENDING_PUSH = "PENDING_PUSH";
    private static final String STAGE_IN_TRANSIT = "IN_TRANSIT";
    private static final String STAGE_PAID = "PAID";
    private static final String STAGE_ALL = "ALL";

    @Resource
    private ErpProjectService projectService;
    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private PayableSourceRegistry payableSourceRegistry;
    @Resource
    private CounterpartyResolver counterpartyResolver;

    @Override
    public PageResult<PayableRespVO> getPayablePage(PayablePageReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), null, null);
        rows = filterByStatus(rows, reqVO.getStatus());
        rows = filterByStage(rows, reqVO.getStage());
        return page(reqVO, rows);
    }

    @Override
    public List<PayableRespVO> getUnpaidList(PayableUnpaidListReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), reqVO.getPayeeType(), reqVO.getPayeeId());
        return rows.stream()
                // 私户垫付由报销侧形成实际应付，采购入库侧不能再次进入付款选源
                .filter(row -> !isPrivateAdvancePurchaseIn(row))
                .filter(row -> nullToZero(row.getAvailableAmount()).signum() != 0)
                .toList();
    }

    @Override
    public List<PayableSummaryRespVO> getSummary(PayableSummaryReqVO reqVO) {
        List<PayableRespVO> rows = buildPayableRows(reqVO.getProjectId(), reqVO.getSourceType(),
                reqVO.getSupplierId(), null, null);
        rows = filterByStatus(rows, reqVO.getStatus());
        rows = filterByStage(rows, reqVO.getStage());
        Map<String, PayableSummaryRespVO> summaryMap = new LinkedHashMap<>();
        for (PayableRespVO row : rows) {
            // 私户垫付仅在明细保留“待私户报销”提示，金额不进入应付汇总
            if (isPrivateAdvancePurchaseIn(row)) {
                continue;
            }
            String key = (row.getProjectId() == null ? "null" : row.getProjectId()) + ":" + row.getSourceType();
            PayableSummaryRespVO summary = summaryMap.computeIfAbsent(key, ignored -> {
                PayableSummaryRespVO vo = new PayableSummaryRespVO();
                vo.setProjectId(row.getProjectId());
                vo.setProjectName(row.getProjectName());
                vo.setSourceType(row.getSourceType());
                vo.setSourceTypeName(row.getSourceTypeName());
                vo.setTotalAmount(zero());
                vo.setPaidAmount(zero());
                vo.setUnpaidAmount(zero());
                vo.setPendingPaymentAmount(zero());
                vo.setAvailableAmount(zero());
                vo.setCount(0L);
                return vo;
            });
            summary.setTotalAmount(scale(summary.getTotalAmount().add(nullToZero(row.getTotalAmount()))));
            summary.setPaidAmount(scale(summary.getPaidAmount().add(nullToZero(row.getPaidAmount()))));
            summary.setUnpaidAmount(scale(summary.getUnpaidAmount().add(nullToZero(row.getUnpaidAmount()))));
            summary.setPendingPaymentAmount(scale(summary.getPendingPaymentAmount()
                    .add(nullToZero(row.getPendingPaymentAmount()))));
            summary.setAvailableAmount(scale(summary.getAvailableAmount()
                    .add(nullToZero(row.getAvailableAmount()))));
            summary.setCount(summary.getCount() + 1);
        }
        return new ArrayList<>(summaryMap.values());
    }

    @Override
    public UnpaidByProjectResult sumUnpaidDetailByProject(Collection<Long> projectIds) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        Set<Long> estimatedProjectIds = new LinkedHashSet<>();
        if (CollUtil.isEmpty(projectIds)) {
            return new UnpaidByProjectResult(result, estimatedProjectIds);
        }
        projectIds.forEach(projectId -> result.put(projectId, zero()));
        for (PayableSource source : payableSourceRegistry.allLedgerSources()) {
            source.accumulateUnpaidByProject(projectIds, result, estimatedProjectIds);
        }
        return new UnpaidByProjectResult(result, estimatedProjectIds);
    }

    // ========== 行构建 ==========

    private List<PayableRespVO> buildPayableRows(Long projectId, String sourceType, Long supplierId,
                                                 String payeeType, Long payeeId) {
        List<PayableSource> sources = payableSourceRegistry.resolveLedgerSources(sourceType);
        List<PayableRespVO> rows = new ArrayList<>();
        for (PayableSource source : sources) {
            rows.addAll(source.loadPayableRows(projectId));
        }
        // 1. 供应商/收款方筛选
        if (supplierId != null) {
            rows.removeIf(row -> !(PayeeTypeEnum.SUPPLIER.getType().equals(row.getPayeeType())
                    && Objects.equals(row.getPayeeId(), supplierId)));
        }
        if (payeeType != null) {
            rows.removeIf(row -> !payeeType.equals(row.getPayeeType()));
        }
        if (payeeId != null) {
            rows.removeIf(row -> !Objects.equals(row.getPayeeId(), payeeId));
        }
        // 2. 批量补充项目、收款方名称与在途待确认占用
        fillProjectNames(rows);
        fillPayeeNames(rows);
        fillPendingPaymentReservations(rows);
        // 3. 按基准日、来源单据倒序
        rows.sort(Comparator.comparing(PayableRespVO::getSourceDate,
                        Comparator.<LocalDate>nullsLast(Comparator.<LocalDate>reverseOrder()))
                .thenComparing(PayableRespVO::getSourceId,
                        Comparator.<Long>nullsLast(Comparator.<Long>reverseOrder())));
        return rows;
    }

    private static List<PayableRespVO> filterByStatus(List<PayableRespVO> rows, Integer status) {
        if (status == null) {
            return rows;
        }
        return rows.stream().filter(row -> status.equals(row.getStatus())).toList();
    }

    private static List<PayableRespVO> filterByStage(List<PayableRespVO> rows, String stage) {
        if (StrUtil.isBlank(stage) || STAGE_ALL.equalsIgnoreCase(stage)) {
            return rows;
        }
        if (STAGE_PENDING_PUSH.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> !isPrivateAdvancePurchaseIn(row))
                    .filter(row -> nullToZero(row.getAvailableAmount()).signum() != 0)
                    .toList();
        }
        if (STAGE_IN_TRANSIT.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> nullToZero(row.getPendingPaymentAmount()).signum() != 0)
                    .toList();
        }
        if (STAGE_PAID.equalsIgnoreCase(stage)) {
            return rows.stream()
                    .filter(row -> PAYABLE_STATUS_PAID.equals(row.getStatus()))
                    .toList();
        }
        return rows;
    }

    private void fillPendingPaymentReservations(List<PayableRespVO> rows) {
        if (CollUtil.isEmpty(rows)) {
            return;
        }
        if (paymentReservationQuery == null) {
            rows.forEach(row -> {
                row.setPendingPaymentAmount(zero());
                row.setAvailableAmount(isPrivateAdvancePurchaseIn(row) ? zero() : scale(row.getUnpaidAmount()));
                row.setPendingPaymentNos(Collections.emptyList());
            });
            return;
        }
        Map<String, PendingPaymentReservation> reservationMap = paymentReservationQuery.getAllPendingReservations();
        for (PayableRespVO row : rows) {
            BigDecimal unpaid = scale(row.getUnpaidAmount());
            if (unpaid.signum() == 0 || isPrivateAdvancePurchaseIn(row)) {
                row.setPendingPaymentAmount(zero());
                row.setAvailableAmount(isPrivateAdvancePurchaseIn(row) ? zero() : unpaid);
                row.setPendingPaymentNos(Collections.emptyList());
                continue;
            }
            String key = row.getSourceType() + ":" + row.getSourceId();
            PendingPaymentReservation reservation = reservationMap.get(key);
            BigDecimal rawPending = reservation != null ? scale(reservation.signedAmount()) : zero();
            List<String> rawNos = reservation != null ? reservation.paymentNos() : Collections.emptyList();
            BigDecimal pending;
            if (unpaid.signum() > 0) {
                pending = rawPending.max(BigDecimal.ZERO).min(unpaid);
            } else {
                pending = rawPending.min(BigDecimal.ZERO).max(unpaid);
            }
            BigDecimal available = scale(unpaid.subtract(pending));
            row.setPendingPaymentAmount(pending);
            row.setAvailableAmount(available);
            row.setPendingPaymentNos(pending.signum() != 0 && !rawNos.isEmpty()
                    ? rawNos : Collections.emptyList());
            if (available.signum() == 0 && pending.signum() != 0) {
                row.setStatusName("待出纳确认");
            }
        }
    }

    private static <T> PageResult<T> page(PageParam pageParam, List<T> rows) {
        int total = rows.size();
        if (PageParam.PAGE_SIZE_NONE.equals(pageParam.getPageSize())) {
            return new PageResult<>(rows, (long) total);
        }
        int fromIndex = Math.min((pageParam.getPageNo() - 1) * pageParam.getPageSize(), total);
        int toIndex = Math.min(fromIndex + pageParam.getPageSize(), total);
        return new PageResult<>(rows.subList(fromIndex, toIndex), (long) total);
    }

    // ========== 名称补充 ==========

    private void fillProjectNames(List<PayableRespVO> rows) {
        Set<Long> projectIds = new LinkedHashSet<>();
        rows.forEach(row -> {
            if (row.getProjectId() != null) {
                projectIds.add(row.getProjectId());
            }
        });
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(projectIds), ErpProjectDO::getId);
        rows.forEach(row -> {
            if (row.getProjectId() != null) {
                ErpProjectDO project = projectMap.get(row.getProjectId());
                row.setProjectName(project != null ? project.getName() : null);
            }
        });
    }

    private void fillPayeeNames(List<PayableRespVO> rows) {
        Set<CounterpartyKey> keys = new LinkedHashSet<>();
        for (PayableRespVO row : rows) {
            if (row.getPayeeId() != null && row.getPayeeType() != null) {
                keys.add(new CounterpartyKey(row.getPayeeType(), row.getPayeeId()));
            }
        }
        Map<CounterpartyKey, String> nameMap = counterpartyResolver.resolveNames(keys);
        for (PayableRespVO row : rows) {
            if (row.getPayeeId() != null && row.getPayeeType() != null) {
                String name = nameMap.get(new CounterpartyKey(row.getPayeeType(), row.getPayeeId()));
                if (StrUtil.isNotBlank(name)) {
                    row.setPayeeName(name);
                }
            }
        }
    }

    // ========== 工具 ==========

    private static boolean isPrivateAdvancePurchaseIn(PayableRespVO row) {
        return PaymentItemBizTypeEnum.PURCHASE_IN.getBizType().equals(row.getSourceType())
                && PurchaseSettlementModeEnum.isPrivateAdvance(row.getSettlementMode());
    }

}
