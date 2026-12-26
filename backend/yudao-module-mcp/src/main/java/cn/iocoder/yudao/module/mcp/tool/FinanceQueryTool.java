package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpMeasurementService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.service.statistics.ErpOverviewService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Group F：财务只读查询内部执行器（严禁任何财务写/审/过账动作）
 */
@Component
public class FinanceQueryTool {

    private static final List<String> SUMMARY_OVERVIEW_FIELDS = List.of(
            "ownerContractAmount", "approvedOutputAmount", "totalCost",
            "investedGrossProfit", "investedGrossProfitRate", "endingStockValuation",
            "referenceGrossProfitWithStock", "receivableBalance", "payableBalance",
            "receivedAmount", "paidAmount", "netCashFlow");

    public static final List<String> CONCRETE_OVERVIEW_FIELDS = List.of(
            "projectId", "projectNo", "projectName",
            "ownerContractAmount", "approvedOutputAmount", "sixCategoryCosts", "totalCost",
            "investedGrossProfit", "investedGrossProfitRate", "endingStockValuation",
            "referenceGrossProfitWithStock", "receivableBalance", "payableBalance",
            "receivedAmount", "paidAmount", "netCashFlow",
            "recentCosts", "recentCostsTotal");

    private static final Set<String> ALLOWED_OVERVIEW_FIELD_SET = new LinkedHashSet<>(CONCRETE_OVERVIEW_FIELDS);

    private final ErpProjectProfitReportService projectProfitReportService;
    private final ErpProjectCostService projectCostService;
    private final ErpPayableQueryService payableQueryService;
    private final ErpFinReceivableService receivableService;
    private final ErpMeasurementService measurementService;
    private final ErpOverviewService overviewService;

    public FinanceQueryTool(ErpProjectProfitReportService projectProfitReportService,
                            ErpProjectCostService projectCostService,
                            ErpPayableQueryService payableQueryService,
                            ErpFinReceivableService receivableService) {
        this(projectProfitReportService, projectCostService, payableQueryService, receivableService, null, null);
    }

    @Autowired
    public FinanceQueryTool(ErpProjectProfitReportService projectProfitReportService,
                            ErpProjectCostService projectCostService,
                            ErpPayableQueryService payableQueryService,
                            ErpFinReceivableService receivableService,
                            ErpMeasurementService measurementService,
                            ErpOverviewService overviewService) {
        this.projectProfitReportService = projectProfitReportService;
        this.projectCostService = projectCostService;
        this.payableQueryService = payableQueryService;
        this.receivableService = receivableService;
        this.measurementService = measurementService;
        this.overviewService = overviewService;
    }

    public McpToolResult erpQueryProjectFinanceOverview(Long projectId) {
        return erpQueryProjectFinanceOverview(projectId, null, null);
    }

    public McpToolResult erpQueryProjectFinanceOverview(Long projectId, List<String> fields, Integer recentCostLimit) {
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        McpAuditContext.setProjectId(projectId);

        ProjectProfitRespVO profit = projectProfitReportService.getProjectProfit(projectId);
        if (profit == null) {
            return McpToolResult.validationError("未找到项目 " + projectId + " 的毛利报表数据");
        }

        Set<String> requestedFields = new LinkedHashSet<>();
        List<String> unknownFields = new ArrayList<>();
        boolean hasExplicitFilter = false;
        if (CollUtil.isNotEmpty(fields)) {
            for (String f : fields) {
                if (StrUtil.isBlank(f)) {
                    continue;
                }
                String trimmed = f.trim();
                if ("summary".equalsIgnoreCase(trimmed)) {
                    hasExplicitFilter = true;
                    requestedFields.addAll(SUMMARY_OVERVIEW_FIELDS);
                } else if ("all".equalsIgnoreCase(trimmed)) {
                    // 全量返回
                } else if (ALLOWED_OVERVIEW_FIELD_SET.contains(trimmed)) {
                    hasExplicitFilter = true;
                    requestedFields.add(trimmed);
                    if ("recentCosts".equals(trimmed)) {
                        requestedFields.add("recentCostsTotal");
                    }
                } else {
                    hasExplicitFilter = true;
                    unknownFields.add(trimmed);
                }
            }
        }
        List<String> warnings = new ArrayList<>();
        if (!unknownFields.isEmpty()) {
            String warn = "已忽略未定义的 fields 键名：" + String.join(", ", unknownFields)
                    + "（允许值：all, summary, " + String.join(", ", CONCRETE_OVERVIEW_FIELDS) + "）";
            warnings.add(warn);
            McpAuditContext.addWarning(warn);
        }
        int costLimit = recentCostLimit != null ? Math.max(0, Math.min(recentCostLimit, 50)) : 5;
        boolean needRecentCosts = costLimit > 0 && (!hasExplicitFilter || requestedFields.contains("recentCosts"));

        PageResult<ProjectCostRespVO> costPage = null;
        if (needRecentCosts) {
            ProjectCostPageReqVO costReq = new ProjectCostPageReqVO();
            costReq.setProjectId(projectId);
            costReq.setPageNo(1);
            costReq.setPageSize(costLimit);
            costPage = projectCostService.getProjectCostPage(costReq);
        }

        Map<String, Object> fullData = new LinkedHashMap<>();
        fullData.put("projectId", profit.getProjectId());
        fullData.put("projectNo", profit.getProjectNo());
        fullData.put("projectName", profit.getProjectName());
        fullData.put("ownerContractAmount", profit.getOwnerContractAmount());
        fullData.put("approvedOutputAmount", profit.getApprovedOutputAmount());
        fullData.put("sixCategoryCosts", Map.of(
                "laborCost", zeroIfNull(profit.getLaborCost()),
                "materialCost", zeroIfNull(profit.getMaterialCost()),
                "machineCost", zeroIfNull(profit.getMachineCost()),
                "expenseCost", zeroIfNull(profit.getExpenseCost()),
                "taxCost", zeroIfNull(profit.getTaxCost()),
                "otherCost", zeroIfNull(profit.getOtherCost())
        ));
        fullData.put("totalCost", zeroIfNull(profit.getTotalCost()));
        fullData.put("investedGrossProfit", zeroIfNull(profit.getInvestedGrossProfit()));
        fullData.put("investedGrossProfitRate", profit.getInvestedGrossProfitRate());
        fullData.put("endingStockValuation", zeroIfNull(profit.getEndingStockValuation()));
        fullData.put("referenceGrossProfitWithStock", zeroIfNull(profit.getReferenceGrossProfitWithStock()));
        fullData.put("receivableBalance", zeroIfNull(profit.getReceivableBalance()));
        fullData.put("payableBalance", zeroIfNull(profit.getPayableBalance()));
        fullData.put("receivedAmount", zeroIfNull(profit.getReceivedAmount()));
        fullData.put("paidAmount", zeroIfNull(profit.getPaidAmount()));
        fullData.put("netCashFlow", zeroIfNull(profit.getNetCashFlow()));
        if (needRecentCosts) {
            List<ProjectCostRespVO> costs = costPage != null && costPage.getList() != null
                    ? costPage.getList() : Collections.emptyList();
            if (costs.size() > costLimit) {
                costs = costs.subList(0, costLimit);
            }
            fullData.put("recentCosts", costs);
            fullData.put("recentCostsTotal", costPage != null && costPage.getTotal() != null ? costPage.getTotal() : costs.size());
        } else {
            fullData.put("recentCosts", Collections.emptyList());
            fullData.put("recentCostsTotal", 0L);
        }

        Map<String, Object> data;
        if (!hasExplicitFilter) {
            data = fullData;
        } else {
            data = new LinkedHashMap<>();
            data.put("projectId", profit.getProjectId());
            data.put("projectNo", profit.getProjectNo());
            data.put("projectName", profit.getProjectName());
            for (String key : requestedFields) {
                if (fullData.containsKey(key)) {
                    data.put(key, fullData.get(key));
                }
            }
        }

        McpAuditContext.setBizRef("PROJECT", projectId, profit.getProjectNo());
        return McpToolResult.ok(
                String.format("项目「%s」审定产值 %s 元，总成本 %s 元，期末 B 料估值 %s 元，参考毛利 %s 元，未付应付 %s 元，甲方应收 %s 元",
                        StrUtil.blankToDefault(profit.getProjectName(), "#" + projectId),
                        zeroIfNull(profit.getApprovedOutputAmount()).toPlainString(),
                        zeroIfNull(profit.getTotalCost()).toPlainString(),
                        zeroIfNull(profit.getEndingStockValuation()).toPlainString(),
                        zeroIfNull(profit.getReferenceGrossProfitWithStock()).toPlainString(),
                        zeroIfNull(profit.getPayableBalance()).toPlainString(),
                        zeroIfNull(profit.getReceivableBalance()).toPlainString()),
                new McpToolResult.BizRef("PROJECT", projectId, profit.getProjectNo()),
                data,
                warnings);
    }

    public McpToolResult erpQueryPayablesAndReceivables(
            Long projectId,
            Long supplierId,
            String type) {
        return erpQueryPayablesAndReceivables(projectId, supplierId, type, null, null, null, null, null, null, null);
    }

    public McpToolResult erpQueryPayablesAndReceivables(
            Long projectId,
            Long supplierId,
            String type,
            Integer status,
            String sourceType,
            Long customerId,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        String queryType = StrUtil.isBlank(type) ? "BOTH" : type.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PAYABLE", "RECEIVABLE", "BOTH").contains(queryType)) {
            return McpToolResult.validationError("不支持的查询维度 type（应为 PAYABLE/RECEIVABLE/BOTH）：" + type);
        }

        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        Map<String, Object> data = new LinkedHashMap<>();
        BigDecimal pageUnpaidPayable = BigDecimal.ZERO;
        BigDecimal totalUnpaidPayableAll = BigDecimal.ZERO;
        BigDecimal pageUnreceivedReceivable = BigDecimal.ZERO;
        BigDecimal totalUnreceivedReceivableAll = BigDecimal.ZERO;

        if ("PAYABLE".equals(queryType) || "BOTH".equals(queryType)) {
            PayablePageReqVO payableReq = new PayablePageReqVO();
            payableReq.setProjectId(projectId);
            payableReq.setSupplierId(supplierId);
            payableReq.setStatus(status);
            payableReq.setSourceType(StrUtil.trimToNull(sourceType));
            payableReq.setPageNo(page);
            payableReq.setPageSize(size);
            PageResult<PayableRespVO> payablePage = payableQueryService.getPayablePage(payableReq);

            PayableSummaryReqVO summaryReq = new PayableSummaryReqVO();
            summaryReq.setProjectId(projectId);
            summaryReq.setSupplierId(supplierId);
            summaryReq.setStatus(status);
            summaryReq.setSourceType(StrUtil.trimToNull(sourceType));
            List<PayableSummaryRespVO> payableSummaries = payableQueryService.getSummary(summaryReq);

            List<PayableRespVO> payableList = payablePage != null && payablePage.getList() != null
                    ? payablePage.getList() : Collections.emptyList();
            long payableTotal = payablePage != null && payablePage.getTotal() != null ? payablePage.getTotal() : 0L;
            for (PayableRespVO row : payableList) {
                if (row.getUnpaidAmount() != null) {
                    pageUnpaidPayable = pageUnpaidPayable.add(row.getUnpaidAmount());
                }
            }
            boolean hasSummaryUnpaid = false;
            if (CollUtil.isNotEmpty(payableSummaries)) {
                for (PayableSummaryRespVO sumRow : payableSummaries) {
                    if (sumRow != null && sumRow.getUnpaidAmount() != null) {
                        totalUnpaidPayableAll = totalUnpaidPayableAll.add(sumRow.getUnpaidAmount());
                        hasSummaryUnpaid = true;
                    }
                }
            }
            if (!hasSummaryUnpaid && payableTotal <= payableList.size()) {
                totalUnpaidPayableAll = pageUnpaidPayable;
            }
            if ("PAYABLE".equals(queryType)) {
                data.put("items", payableList);
                data.put("total", payableTotal);
                data.put("pageNo", page);
                data.put("pageSize", size);
            } else {
                data.put("payablePage", payablePage);
            }
            data.put("payableSummaries", payableSummaries != null ? payableSummaries : Collections.emptyList());
            data.put("totalUnpaidAmount", totalUnpaidPayableAll);
            data.put("pageUnpaidPayableAmount", pageUnpaidPayable);
        }

        if ("RECEIVABLE".equals(queryType) || "BOTH".equals(queryType)) {
            ReceivablePageReqVO recReq = new ReceivablePageReqVO();
            recReq.setProjectId(projectId);
            recReq.setCustomerId(customerId);
            recReq.setStatus(status);
            recReq.setSourceType(StrUtil.trimToNull(sourceType));
            java.time.LocalDate start = McpToolSupport.parseDate(startDate, null);
            java.time.LocalDate end = McpToolSupport.parseDate(endDate, null);
            if (start != null || end != null) {
                recReq.setDueDate(new java.time.LocalDate[]{
                        start != null ? start : java.time.LocalDate.of(2000, 1, 1),
                        end != null ? end : java.time.LocalDate.of(2099, 12, 31)
                });
            }
            recReq.setPageNo(page);
            recReq.setPageSize(size);
            PageResult<ReceivableRespVO> receivablePage = receivableService.getReceivablePage(recReq);
            List<ReceivableRespVO> recList = receivablePage != null && receivablePage.getList() != null
                    ? receivablePage.getList() : Collections.emptyList();
            long recTotal = receivablePage != null && receivablePage.getTotal() != null ? receivablePage.getTotal() : 0L;
            for (ReceivableRespVO row : recList) {
                if (row.getUnreceivedAmount() != null) {
                    pageUnreceivedReceivable = pageUnreceivedReceivable.add(row.getUnreceivedAmount());
                }
            }
            totalUnreceivedReceivableAll = pageUnreceivedReceivable;
            if (recTotal > recList.size()) {
                ReceivablePageReqVO allRecReq = new ReceivablePageReqVO();
                allRecReq.setProjectId(recReq.getProjectId());
                allRecReq.setCustomerId(recReq.getCustomerId());
                allRecReq.setStatus(recReq.getStatus());
                allRecReq.setSourceType(recReq.getSourceType());
                allRecReq.setDueDate(recReq.getDueDate());
                allRecReq.setPageNo(1);
                allRecReq.setPageSize(PageParam.PAGE_SIZE_NONE);
                PageResult<ReceivableRespVO> allRecPage = receivableService.getReceivablePage(allRecReq);
                if (allRecPage != null && CollUtil.isNotEmpty(allRecPage.getList())) {
                    BigDecimal sumAll = BigDecimal.ZERO;
                    for (ReceivableRespVO row : allRecPage.getList()) {
                        if (row.getUnreceivedAmount() != null) {
                            sumAll = sumAll.add(row.getUnreceivedAmount());
                        }
                    }
                    totalUnreceivedReceivableAll = sumAll;
                }
            }
            if ("RECEIVABLE".equals(queryType)) {
                data.put("items", recList);
                data.put("total", recTotal);
                data.put("pageNo", page);
                data.put("pageSize", size);
            } else {
                data.put("receivablePage", receivablePage);
            }
            data.put("totalUnreceivedAmount", totalUnreceivedReceivableAll);
            data.put("pageUnreceivedReceivableAmount", pageUnreceivedReceivable);
        }

        return McpToolResult.ok(
                String.format("已查询往来台账（维度=%s，未付应付合计 %s 元[本页 %s 元]，未收应收合计 %s 元[本页 %s 元]）",
                        queryType,
                        totalUnpaidPayableAll.toPlainString(), pageUnpaidPayable.toPlainString(),
                        totalUnreceivedReceivableAll.toPlainString(), pageUnreceivedReceivable.toPlainString()),
                data);
    }

    public McpToolResult erpQueryMeasurements(
            Long projectId,
            Long contractId,
            String periodYm,
            Integer status,
            String stage,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (measurementService == null) {
            return McpToolResult.validationError("月度计量查询服务未初始化");
        }
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        MeasurementPageReqVO req = new MeasurementPageReqVO();
        req.setProjectId(projectId);
        req.setContractId(contractId);
        req.setPeriodYm(StrUtil.trimToNull(periodYm));
        req.setStatus(status);
        req.setStage(StrUtil.trimToNull(stage));
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start != null || end != null) {
            req.setMeasureDate(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<MeasurementRespVO> resultPage = measurementService.getMeasurementPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<MeasurementRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到月度计量单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpQueryOverviewTodos(Long projectId) {
        if (overviewService == null) {
            return McpToolResult.validationError("概览统计服务未初始化");
        }
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        ErpOverviewRespVO overview = overviewService.getOverview(projectId);
        if (overview == null) {
            return McpToolResult.validationError("未获取到经营概览与待办数据");
        }

        List<ErpOverviewRespVO.TodoItem> todos = overview.getTodos() != null
                ? overview.getTodos() : Collections.emptyList();
        long pendingTodoTotal = 0L;
        for (ErpOverviewRespVO.TodoItem item : todos) {
            if (item != null && item.getCount() != null) {
                pendingTodoTotal += item.getCount();
            }
        }
        List<ErpOverviewRespVO.ProjectItem> activeProjects = overview.getProjects() != null
                ? overview.getProjects() : Collections.emptyList();

        Map<String, Object> kpiMap = new LinkedHashMap<>();
        if (overview.getKpi() != null) {
            ErpOverviewRespVO.Kpi kpi = overview.getKpi();
            kpiMap.put("projectTotal", kpi.getProjectTotal());
            kpiMap.put("projectActive", kpi.getProjectActive());
            kpiMap.put("projectNotStarted", kpi.getProjectNotStarted());
            kpiMap.put("workerActive", kpi.getWorkerActive());
            kpiMap.put("todayAttendance", kpi.getTodayAttendance());
            kpiMap.put("monthPurchaseInCount", kpi.getMonthPurchaseInCount());
            kpiMap.put("monthPurchaseInAmount", zeroIfNull(kpi.getMonthPurchaseInAmount()));
            kpiMap.put("monthShiftDays", zeroIfNull(kpi.getMonthShiftDays()));
            kpiMap.put("monthDailyMeasureAmount", zeroIfNull(kpi.getMonthDailyMeasureAmount()));
        }

        Map<String, Object> stockMap = new LinkedHashMap<>();
        if (overview.getStock() != null) {
            stockMap.put("ownerAItemCount", overview.getStock().getOwnerAItemCount());
            stockMap.put("ownerBItemCount", overview.getStock().getOwnerBItemCount());
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today", overview.getToday());
        data.put("projectId", overview.getProjectId() != null ? overview.getProjectId() : projectId);
        data.put("kpi", kpiMap);
        data.put("stock", stockMap);
        data.put("todos", todos);
        data.put("pendingTodoTotal", pendingTodoTotal);
        data.put("activeProjects", activeProjects);

        long activeCount = overview.getKpi() != null && overview.getKpi().getProjectActive() != null
                ? overview.getKpi().getProjectActive() : activeProjects.size();
        return McpToolResult.ok(
                String.format("已查询经营概览与待办（日期 %s，在建项目 %d 个，待办合计 %d 条）",
                        StrUtil.nullToEmpty(overview.getToday()),
                        activeCount,
                        pendingTodoTotal),
                data);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
