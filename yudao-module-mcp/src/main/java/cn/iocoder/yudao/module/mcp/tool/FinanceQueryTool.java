package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

/**
 * Group F：财务只读查询 MCP 工具（严禁任何财务写/审/过账动作）
 */
@Component
@RequiredArgsConstructor
public class FinanceQueryTool {

    private final ErpProjectProfitReportService projectProfitReportService;
    private final ErpProjectCostService projectCostService;
    private final ErpPayableQueryService payableQueryService;
    private final ErpFinReceivableService receivableService;

    @Tool(name = "erp_query_project_finance_overview",
            description = "只读汇总项目财务概览：审定产值、6类有效成本（人工/材料/机械/费用/税金/其他）、期末在库 B 料估值、参考毛利、未付应付/甲方应收及近期成本明细。")
    @McpAudit(toolName = "erp_query_project_finance_overview", module = "FINANCE_QUERY", actionType = "READ", bizType = "PROJECT_PROFIT")
    @PreAuthorize("@ss.hasPermission('erp:report:profit:query') and @ss.hasPermission('erp:project-cost:query')")
    public McpToolResult erpQueryProjectFinanceOverview(
            @ToolParam(description = "项目编号") Long projectId) {
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        McpAuditContext.setProjectId(projectId);

        ProjectProfitRespVO profit = projectProfitReportService.getProjectProfit(projectId);
        if (profit == null) {
            return McpToolResult.validationError("未找到项目 " + projectId + " 的毛利报表数据");
        }

        ProjectCostPageReqVO costReq = new ProjectCostPageReqVO();
        costReq.setProjectId(projectId);
        costReq.setPageNo(1);
        costReq.setPageSize(20);
        PageResult<ProjectCostRespVO> costPage = projectCostService.getProjectCostPage(costReq);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", profit.getProjectId());
        data.put("projectNo", profit.getProjectNo());
        data.put("projectName", profit.getProjectName());
        data.put("ownerContractAmount", profit.getOwnerContractAmount());
        data.put("approvedOutputAmount", profit.getApprovedOutputAmount());
        data.put("sixCategoryCosts", Map.of(
                "laborCost", zeroIfNull(profit.getLaborCost()),
                "materialCost", zeroIfNull(profit.getMaterialCost()),
                "machineCost", zeroIfNull(profit.getMachineCost()),
                "expenseCost", zeroIfNull(profit.getExpenseCost()),
                "taxCost", zeroIfNull(profit.getTaxCost()),
                "otherCost", zeroIfNull(profit.getOtherCost())
        ));
        data.put("totalCost", zeroIfNull(profit.getTotalCost()));
        data.put("investedGrossProfit", zeroIfNull(profit.getInvestedGrossProfit()));
        data.put("investedGrossProfitRate", profit.getInvestedGrossProfitRate());
        data.put("endingStockValuation", zeroIfNull(profit.getEndingStockValuation()));
        data.put("referenceGrossProfitWithStock", zeroIfNull(profit.getReferenceGrossProfitWithStock()));
        data.put("receivableBalance", zeroIfNull(profit.getReceivableBalance()));
        data.put("payableBalance", zeroIfNull(profit.getPayableBalance()));
        data.put("receivedAmount", zeroIfNull(profit.getReceivedAmount()));
        data.put("paidAmount", zeroIfNull(profit.getPaidAmount()));
        data.put("netCashFlow", zeroIfNull(profit.getNetCashFlow()));
        data.put("recentCosts", costPage != null ? costPage.getList() : Collections.emptyList());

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
                data);
    }

    @Tool(name = "erp_query_payables_and_receivables",
            description = "只读查询项目或供应商的统一未付应付台账与甲方应收台账明细及未结汇总。")
    @McpAudit(toolName = "erp_query_payables_and_receivables", module = "FINANCE_QUERY", actionType = "READ", bizType = "PAYABLE_RECEIVABLE")
    @PreAuthorize("@ss.hasPermission('erp:payable:query') and @ss.hasPermission('erp:receivable:query')")
    public McpToolResult erpQueryPayablesAndReceivables(
            @ToolParam(required = false, description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "供应商编号（仅筛选采购应付与退货）") Long supplierId,
            @ToolParam(required = false, description = "查询维度：PAYABLE / RECEIVABLE / BOTH（默认 BOTH）") String type) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        String queryType = StrUtil.isBlank(type) ? "BOTH" : type.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PAYABLE", "RECEIVABLE", "BOTH").contains(queryType)) {
            return McpToolResult.validationError("不支持的查询维度 type（应为 PAYABLE/RECEIVABLE/BOTH）：" + type);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        BigDecimal totalUnpaidPayable = BigDecimal.ZERO;
        BigDecimal totalUnreceivedReceivable = BigDecimal.ZERO;

        if ("PAYABLE".equals(queryType) || "BOTH".equals(queryType)) {
            PayablePageReqVO payableReq = new PayablePageReqVO();
            payableReq.setProjectId(projectId);
            payableReq.setSupplierId(supplierId);
            payableReq.setPageNo(1);
            payableReq.setPageSize(30);
            PageResult<PayableRespVO> payablePage = payableQueryService.getPayablePage(payableReq);

            PayableSummaryReqVO summaryReq = new PayableSummaryReqVO();
            summaryReq.setProjectId(projectId);
            summaryReq.setSupplierId(supplierId);
            List<PayableSummaryRespVO> payableSummaries = payableQueryService.getSummary(summaryReq);

            if (payablePage != null && CollUtil.isNotEmpty(payablePage.getList())) {
                for (PayableRespVO row : payablePage.getList()) {
                    if (row.getUnpaidAmount() != null) {
                        totalUnpaidPayable = totalUnpaidPayable.add(row.getUnpaidAmount());
                    }
                }
            }
            data.put("payablePage", payablePage);
            data.put("payableSummaries", payableSummaries != null ? payableSummaries : Collections.emptyList());
            data.put("pageUnpaidPayableAmount", totalUnpaidPayable);
        }

        if ("RECEIVABLE".equals(queryType) || "BOTH".equals(queryType)) {
            ReceivablePageReqVO recReq = new ReceivablePageReqVO();
            recReq.setProjectId(projectId);
            recReq.setPageNo(1);
            recReq.setPageSize(30);
            PageResult<ReceivableRespVO> receivablePage = receivableService.getReceivablePage(recReq);
            if (receivablePage != null && CollUtil.isNotEmpty(receivablePage.getList())) {
                for (ReceivableRespVO row : receivablePage.getList()) {
                    if (row.getUnreceivedAmount() != null) {
                        totalUnreceivedReceivable = totalUnreceivedReceivable.add(row.getUnreceivedAmount());
                    }
                }
            }
            data.put("receivablePage", receivablePage);
            data.put("pageUnreceivedReceivableAmount", totalUnreceivedReceivable);
        }

        return McpToolResult.ok(
                String.format("已查询往来台账（维度=%s，本页未付应付 %s 元，本页未收应收 %s 元）",
                        queryType, totalUnpaidPayable.toPlainString(), totalUnreceivedReceivable.toPlainString()),
                data);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
