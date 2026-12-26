package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixGrandTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixTotalsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpAttendanceMealMatrixService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 劳务餐费台账、餐费汇总单与考勤就餐矩阵 MCP 工具
 */
@Component
@RequiredArgsConstructor
public class LaborMealTool {

    private static final List<String> ALIAS_PREFIXES = List.of("老", "小", "大", "阿");
    private static final Pattern YEAR_MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final String IDEMPOTENCY_SAVE_DRAFT = "erp_save_meal_record_draft";

    private final ErpMealRecordService mealRecordService;
    private final ErpAttendanceMealMatrixService attendanceMealMatrixService;
    private final ErpAiMemoryService memoryService;
    private final McpIdempotencyService idempotencyService;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MealRecordLineItem {
        private Long workerId;
        private String workerName;
        private Integer mealPortions;
        private String remark;
    }

    public McpToolResult erpQueryMealRecords(
            Long projectId,
            String startDate,
            String endDate,
            String mealType,
            Integer status,
            Integer paymentStatus,
            String payeeName,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        String normalizedMealType = null;
        if (StrUtil.isNotBlank(mealType)) {
            normalizedMealType = mealType.trim().toUpperCase(Locale.ROOT);
            if (!MealTypeEnum.isValid(normalizedMealType)) {
                return McpToolResult.validationError("餐次 mealType 仅支持 LUNCH（中餐）或 DINNER（晚餐）");
            }
        }
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start != null && end != null && start.isAfter(end)) {
            return McpToolResult.validationError("开始日期 startDate 不能晚于结束日期 endDate");
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        MealRecordPageReqVO req = new MealRecordPageReqVO();
        req.setProjectId(projectId);
        req.setMealType(normalizedMealType);
        req.setStatus(status);
        req.setPaymentStatus(paymentStatus);
        req.setPayeeName(StrUtil.trimToNull(payeeName));
        if (start != null || end != null) {
            req.setMealDateRange(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<MealRecordRespVO> resultPage = mealRecordService.getMealRecordPage(req);
        MealRecordSummaryRespVO summary = mealRecordService.getMealRecordSummary(req);

        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<MealRecordRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        data.put("summary", summary);
        return McpToolResult.ok("查询到餐费记录共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpSaveMealRecordDraft(
            Long projectId,
            String mealDate,
            String mealType,
            BigDecimal unitPrice,
            String payeeName,
            List<String> workerNames,
            List<MealRecordLineItem> items,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, IDEMPOTENCY_SAVE_DRAFT, idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (StrUtil.isBlank(mealType)) {
            return McpToolResult.validationError("餐次 mealType 不能为空，仅支持 LUNCH（中餐）或 DINNER（晚餐）");
        }
        String normalizedMealType = mealType.trim().toUpperCase(Locale.ROOT);
        if (!MealTypeEnum.isValid(normalizedMealType)) {
            return McpToolResult.validationError("餐次 mealType 仅支持 LUNCH（中餐）或 DINNER（晚餐）");
        }
        LocalDate date = McpToolSupport.parseDate(mealDate, LocalDate.now());
        McpAuditContext.setProjectId(projectId);

        BigDecimal resolvedUnitPrice = unitPrice != null
                ? unitPrice
                : mealRecordService.getDefaultUnitPrice(projectId, normalizedMealType);
        if (resolvedUnitPrice == null || resolvedUnitPrice.signum() <= 0) {
            return McpToolResult.validationError("餐标单价 unitPrice 未提供且该项目无可用默认餐标，请传入大于 0 的 unitPrice");
        }
        if (CollUtil.isEmpty(items) && CollUtil.isEmpty(workerNames)) {
            return McpToolResult.validationError("用餐明细 items 与 workerNames 不能同时为空");
        }

        List<MealRecordCandidateRespVO> candidates = mealRecordService.getCandidates(projectId, date);
        if (CollUtil.isEmpty(candidates)) {
            return McpToolResult.validationError("项目 " + projectId + " 在 " + date + " 无可用的在职候选工人");
        }

        Map<Long, MealRecordCandidateRespVO> candidateById = new LinkedHashMap<>();
        for (MealRecordCandidateRespVO candidate : candidates) {
            candidateById.put(candidate.getWorkerId(), candidate);
        }
        List<MemoryMarkdownEngine.MemoryTableRow> memoryRows = loadWorkerMemoryRows(projectId);

        List<MealRecordItemSaveReqVO> saveItems = new ArrayList<>();
        Set<Long> seenWorkerIds = new LinkedHashSet<>();
        int totalPortions = 0;

        if (CollUtil.isNotEmpty(items)) {
            for (MealRecordLineItem line : items) {
                if (line == null) {
                    continue;
                }
                Long resolvedId = line.getWorkerId();
                String displayLabel;
                if (resolvedId != null) {
                    MealRecordCandidateRespVO candidate = candidateById.get(resolvedId);
                    if (candidate == null) {
                        return McpToolResult.validationError("用餐明细中的工人编号(" + resolvedId + ")不在当日候选人中");
                    }
                    displayLabel = StrUtil.blankToDefault(candidate.getWorkerName(), String.valueOf(resolvedId));
                } else {
                    if (StrUtil.isBlank(line.getWorkerName())) {
                        return McpToolResult.validationError("用餐明细必须提供 workerId 或 workerName");
                    }
                    String rawName = line.getWorkerName().trim();
                    List<MealRecordCandidateRespVO> matched = matchCandidates(rawName, candidates, memoryRows);
                    if (matched.size() != 1) {
                        return buildAmbiguousResult("工人「" + rawName + "」", matched, candidates);
                    }
                    resolvedId = matched.get(0).getWorkerId();
                    displayLabel = StrUtil.blankToDefault(matched.get(0).getWorkerName(), rawName);
                }
                int portions = line.getMealPortions() != null ? line.getMealPortions() : 1;
                if (portions < 1) {
                    return McpToolResult.validationError("工人「" + displayLabel + "」的餐份数不能小于 1");
                }
                if (!seenWorkerIds.add(resolvedId)) {
                    return McpToolResult.validationError("工人「" + displayLabel + "」重复录入，请合并餐份数后重试");
                }
                MealRecordItemSaveReqVO saveItem = new MealRecordItemSaveReqVO();
                saveItem.setWorkerId(resolvedId);
                saveItem.setMealPortions(portions);
                saveItem.setRemark(StrUtil.trimToNull(line.getRemark()));
                saveItems.add(saveItem);
                totalPortions += portions;
            }
        }

        if (CollUtil.isNotEmpty(workerNames)) {
            for (String rawNameInput : workerNames) {
                if (StrUtil.isBlank(rawNameInput)) {
                    continue;
                }
                String rawName = rawNameInput.trim();
                List<MealRecordCandidateRespVO> matched = matchCandidates(rawName, candidates, memoryRows);
                if (matched.size() != 1) {
                    return buildAmbiguousResult("工人「" + rawName + "」", matched, candidates);
                }
                MealRecordCandidateRespVO candidate = matched.get(0);
                Long resolvedId = candidate.getWorkerId();
                String displayLabel = StrUtil.blankToDefault(candidate.getWorkerName(), rawName);
                if (!seenWorkerIds.add(resolvedId)) {
                    return McpToolResult.validationError("工人「" + displayLabel + "」重复录入，请合并餐份数后重试");
                }
                MealRecordItemSaveReqVO saveItem = new MealRecordItemSaveReqVO();
                saveItem.setWorkerId(resolvedId);
                saveItem.setMealPortions(1);
                saveItems.add(saveItem);
                totalPortions += 1;
            }
        }

        if (saveItems.isEmpty()) {
            return McpToolResult.validationError("用餐明细 items 与 workerNames 均无有效工人记录");
        }

        MealRecordSaveReqVO reqVO = new MealRecordSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setMealDate(date);
        reqVO.setMealType(normalizedMealType);
        reqVO.setUnitPrice(resolvedUnitPrice);
        reqVO.setPayeeName(StrUtil.trimToNull(payeeName));
        reqVO.setRemark(StrUtil.trimToNull(remark));
        reqVO.setItems(saveItems);

        // 安全红线：仅保存为草稿（status=0），严禁调用 confirmMealRecord / saveAndConfirmMealRecord
        Long recordId = mealRecordService.saveMealRecord(reqVO);
        MealRecordRespVO saved = mealRecordService.getMealRecord(recordId);
        String recordNo = saved != null ? StrUtil.nullToEmpty(saved.getNo()) : "";
        Integer savedStatus = saved != null && saved.getStatus() != null
                ? saved.getStatus() : MealRecordStatusEnum.DRAFT.getStatus();
        Integer savedMealCount = saved != null && saved.getMealCount() != null
                ? saved.getMealCount() : totalPortions;
        BigDecimal savedTotalAmount = saved != null && saved.getTotalAmount() != null
                ? saved.getTotalAmount() : resolvedUnitPrice.multiply(BigDecimal.valueOf(totalPortions));

        McpAuditContext.setBizRef(DocumentBizTypeConstants.MEAL_RECORD, recordId, recordNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(
                DocumentBizTypeConstants.MEAL_RECORD, recordId, recordNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", recordId);
        data.put("no", recordNo);
        data.put("projectId", projectId);
        data.put("mealDate", date.toString());
        data.put("mealType", normalizedMealType);
        data.put("mealTypeName", MealTypeEnum.getNameByType(normalizedMealType));
        data.put("unitPrice", resolvedUnitPrice);
        data.put("workerCount", saveItems.size());
        data.put("mealCount", savedMealCount);
        data.put("totalAmount", savedTotalAmount);
        data.put("payeeName", saved != null ? saved.getPayeeName() : StrUtil.trimToNull(payeeName));
        data.put("status", savedStatus);
        data.put("remark", saved != null ? saved.getRemark() : StrUtil.trimToNull(remark));

        McpToolResult result = McpToolResult.ok(
                String.format("已保存 %s %s餐费草稿（%s，共 %d 人 / %d 份，餐标 %s 元，合计 %s 元，状态草稿）",
                        date,
                        MealTypeEnum.getNameByType(normalizedMealType),
                        StrUtil.blankToDefault(recordNo, "#" + recordId),
                        saveItems.size(),
                        savedMealCount,
                        resolvedUnitPrice.stripTrailingZeros().toPlainString(),
                        savedTotalAmount.stripTrailingZeros().toPlainString()),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, IDEMPOTENCY_SAVE_DRAFT, idempotencyKey, result);
    }

    public McpToolResult erpQueryMealSettlements(
            Long projectId,
            String keyword,
            String startDate,
            String endDate,
            String payeeName,
            Integer paymentStatus,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start != null && end != null && start.isAfter(end)) {
            return McpToolResult.validationError("开始日期 startDate 不能晚于结束日期 endDate");
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        MealSettlementPageReqVO req = new MealSettlementPageReqVO();
        req.setProjectId(projectId);
        req.setNo(StrUtil.trimToNull(keyword));
        req.setPayeeName(StrUtil.trimToNull(payeeName));
        req.setPaymentStatus(paymentStatus);
        if (start != null || end != null) {
            req.setDateRange(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<MealSettlementRespVO> resultPage = mealRecordService.getMealSettlementPage(req);
        MealSettlementSummaryRespVO summary = mealRecordService.getMealSettlementSummary(req);

        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<MealSettlementRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        data.put("summary", summary);
        return McpToolResult.ok("查询到餐费汇总单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpQueryAttendanceMealMatrix(Long projectId, String month) {
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        String resolvedMonth;
        if (StrUtil.isBlank(month)) {
            resolvedMonth = YearMonth.now().toString();
        } else {
            String trimmed = month.trim();
            if (!YEAR_MONTH_PATTERN.matcher(trimmed).matches()) {
                return McpToolResult.validationError("月份 month 格式不正确（应为 yyyy-MM）：" + month);
            }
            resolvedMonth = YearMonth.parse(trimmed).toString();
        }
        McpAuditContext.setProjectId(projectId);

        AttendanceMealMatrixRespVO matrix = attendanceMealMatrixService.getMonthlyMatrix(projectId, resolvedMonth);
        boolean hasRecords = matrix != null && Boolean.TRUE.equals(matrix.getHasRecords());
        int workerCount = matrix != null && matrix.getWorkers() != null ? matrix.getWorkers().size() : 0;
        int dayCount = matrix != null && matrix.getDays() != null ? matrix.getDays().size() : 0;

        AttendanceMealMatrixGrandTotalsRespVO grandTotals = matrix != null ? matrix.getGrandTotals() : null;
        AttendanceMealMatrixTotalsRespVO confirmed = grandTotals != null ? grandTotals.getConfirmed() : null;
        AttendanceMealMatrixTotalsRespVO unconfirmed = grandTotals != null ? grandTotals.getUnconfirmed() : null;

        long confirmedLunch = confirmed != null && confirmed.getLunchPortions() != null ? confirmed.getLunchPortions() : 0L;
        long confirmedDinner = confirmed != null && confirmed.getDinnerPortions() != null ? confirmed.getDinnerPortions() : 0L;
        long unconfirmedLunch = unconfirmed != null && unconfirmed.getLunchPortions() != null ? unconfirmed.getLunchPortions() : 0L;
        long unconfirmedDinner = unconfirmed != null && unconfirmed.getDinnerPortions() != null ? unconfirmed.getDinnerPortions() : 0L;
        long totalMealPortions = confirmedLunch + confirmedDinner + unconfirmedLunch + unconfirmedDinner;

        BigDecimal confirmedAttendanceDays = confirmed != null && confirmed.getAttendanceDays() != null
                ? confirmed.getAttendanceDays() : BigDecimal.ZERO;
        BigDecimal unconfirmedAttendanceDays = unconfirmed != null && unconfirmed.getAttendanceDays() != null
                ? unconfirmed.getAttendanceDays() : BigDecimal.ZERO;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("hasRecords", hasRecords);
        summary.put("workerCount", workerCount);
        summary.put("dayCount", dayCount);
        summary.put("confirmedAttendanceDays", confirmedAttendanceDays);
        summary.put("unconfirmedAttendanceDays", unconfirmedAttendanceDays);
        summary.put("confirmedLunchPortions", confirmedLunch);
        summary.put("confirmedDinnerPortions", confirmedDinner);
        summary.put("unconfirmedLunchPortions", unconfirmedLunch);
        summary.put("unconfirmedDinnerPortions", unconfirmedDinner);
        summary.put("totalMealPortions", totalMealPortions);
        summary.put("confirmedMealAmount", confirmed != null && confirmed.getMealAmount() != null
                ? confirmed.getMealAmount() : BigDecimal.ZERO);
        summary.put("unconfirmedMealAmount", unconfirmed != null && unconfirmed.getMealAmount() != null
                ? unconfirmed.getMealAmount() : BigDecimal.ZERO);
        summary.put("confirmedAttendanceAmount", confirmed != null && confirmed.getAttendanceAmount() != null
                ? confirmed.getAttendanceAmount() : BigDecimal.ZERO);
        summary.put("unconfirmedAttendanceAmount", unconfirmed != null && unconfirmed.getAttendanceAmount() != null
                ? unconfirmed.getAttendanceAmount() : BigDecimal.ZERO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", projectId);
        data.put("selectedMonth", matrix != null && StrUtil.isNotBlank(matrix.getSelectedMonth())
                ? matrix.getSelectedMonth() : resolvedMonth);
        data.put("hasRecords", hasRecords);
        data.put("summary", summary);
        data.put("matrix", matrix);

        String msg = hasRecords
                ? String.format("项目 %d 在 %s 共有 %d 名工人、累计 %d 份餐次（已确认 %d 份 / 未确认 %d 份）",
                        projectId, resolvedMonth, workerCount, totalMealPortions,
                        confirmedLunch + confirmedDinner, unconfirmedLunch + unconfirmedDinner)
                : String.format("项目 %d 在 %s 暂无考勤或就餐记录", projectId, resolvedMonth);
        return McpToolResult.ok(msg, data);
    }

    private List<MemoryMarkdownEngine.MemoryTableRow> loadWorkerMemoryRows(Long projectId) {
        List<MemoryMarkdownEngine.MemoryTableRow> rows = new ArrayList<>();
        AiMemoryContentRespVO projectDoc = safeReadMemory("project-" + projectId);
        if (projectDoc != null && CollUtil.isNotEmpty(projectDoc.getSection1Rows())) {
            rows.addAll(projectDoc.getSection1Rows());
        }
        AiMemoryContentRespVO globalDoc = safeReadMemory(MemoryMarkdownEngine.SCOPE_GLOBAL);
        if (globalDoc != null && CollUtil.isNotEmpty(globalDoc.getSection1Rows())) {
            rows.addAll(globalDoc.getSection1Rows());
        }
        return rows;
    }

    private AiMemoryContentRespVO safeReadMemory(String scope) {
        try {
            return memoryService.getContent(scope);
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<MealRecordCandidateRespVO> matchCandidates(String rawName,
                                                            List<MealRecordCandidateRespVO> candidates,
                                                            List<MemoryMarkdownEngine.MemoryTableRow> memoryRows) {
        // 1. 先查项目+全局记忆精确别名映射（type 为空或 WORKER）
        for (MemoryMarkdownEngine.MemoryTableRow row : memoryRows) {
            if (StrUtil.isNotBlank(row.getType()) && !"WORKER".equalsIgnoreCase(row.getType().trim())) {
                continue;
            }
            if (!StrUtil.equalsIgnoreCase(StrUtil.trim(row.getKey()), rawName)) {
                continue;
            }
            Long targetId = safeToLong(row.getTargetId());
            if (targetId != null) {
                List<MealRecordCandidateRespVO> byId = candidates.stream()
                        .filter(c -> Objects.equals(c.getWorkerId(), targetId))
                        .toList();
                if (byId.size() == 1) {
                    return byId;
                }
            }
            if (StrUtil.isNotBlank(row.getStandardName())) {
                List<MealRecordCandidateRespVO> byStdName = candidates.stream()
                        .filter(c -> StrUtil.equalsIgnoreCase(c.getWorkerName(), row.getStandardName().trim()))
                        .toList();
                if (byStdName.size() == 1) {
                    return byStdName;
                }
            }
        }

        // 2. 精确姓名匹配
        List<MealRecordCandidateRespVO> exact = candidates.stream()
                .filter(c -> StrUtil.equalsIgnoreCase(c.getWorkerName(), rawName))
                .toList();
        if (!exact.isEmpty()) {
            return exact;
        }

        // 3. 子串包含匹配
        List<MealRecordCandidateRespVO> fuzzy = candidates.stream()
                .filter(c -> c.getWorkerName() != null && c.getWorkerName().contains(rawName))
                .toList();
        if (!fuzzy.isEmpty()) {
            return fuzzy;
        }

        // 4. 常见称谓前缀匹配
        for (String prefix : ALIAS_PREFIXES) {
            if (rawName.startsWith(prefix) && rawName.length() > prefix.length()) {
                String stem = rawName.substring(prefix.length());
                List<MealRecordCandidateRespVO> stemMatched = candidates.stream()
                        .filter(c -> c.getWorkerName() != null && c.getWorkerName().contains(stem))
                        .toList();
                if (!stemMatched.isEmpty()) {
                    return stemMatched;
                }
            }
        }
        return Collections.emptyList();
    }

    private Long safeToLong(Object raw) {
        try {
            return McpToolSupport.toLong(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private McpToolResult buildAmbiguousResult(String label,
                                               List<MealRecordCandidateRespVO> matched,
                                               List<MealRecordCandidateRespVO> allCandidates) {
        List<MealRecordCandidateRespVO> list = CollUtil.isNotEmpty(matched) ? matched : allCandidates;
        List<Map<String, Object>> candidateItems = list.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("workerId", c.getWorkerId());
            m.put("workerNo", c.getWorkerNo());
            m.put("workerName", c.getWorkerName());
            m.put("workTypeName", StrUtil.nullToEmpty(c.getWorkTypeName()));
            m.put("checkedInToday", Boolean.TRUE.equals(c.getCheckedInToday()));
            return m;
        }).toList();
        String msg = CollUtil.isEmpty(matched)
                ? label + "未匹配到候选工人，请确认具体姓名后重试（本次未落库）"
                : label + "匹配到 " + matched.size() + " 位候选工人，请向用户确认具体人选（本次未落库）";
        return McpToolResult.ambiguous(msg, candidateItems);
    }

}
