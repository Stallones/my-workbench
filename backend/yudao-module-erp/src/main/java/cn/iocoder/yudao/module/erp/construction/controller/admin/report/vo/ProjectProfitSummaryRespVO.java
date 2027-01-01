package cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目毛利报表汇总 Response VO")
@Data
public class ProjectProfitSummaryRespVO {

    @Schema(description = "当前筛选范围内的真实工程项目数量（不含公司公共费用项目 OVERHEAD）", example = "10")
    private Integer projectCount;

    @Schema(description = "工程项目投入口径毛利小计（不含 OVERHEAD），单位：元", example = "1350000.000000")
    private BigDecimal projectInvestedGrossProfitSubtotal;

    @Schema(description = "工程项目含期末库存参考毛利小计（不含 OVERHEAD），单位：元", example = "1750000.000000")
    private BigDecimal projectReferenceGrossProfitSubtotal;

    @Schema(description = "公司公共费用合计（OVERHEAD 项目总成本），单位：元", example = "50000.000000")
    private BigDecimal overheadCostTotal;

    @Schema(description = "未归属项目历史采购付款（全公司兜底校验栏，不随筛选条件变化），单位：元",
            example = "12000.000000")
    private BigDecimal unattributedHistoricalPaymentAmount;

    @Schema(description = "期末在库 B 料估值合计（当前筛选范围），单位：元", example = "400000.000000")
    private BigDecimal totalEndingStockValuation;

    @Schema(description = "业主合同额合计（当前筛选范围），单位：元", example = "10000000.000000")
    private BigDecimal totalOwnerContractAmount;

    @Schema(description = "累计审定产值合计（当前筛选范围），单位：元", example = "5000000.000000")
    private BigDecimal totalApprovedOutputAmount;

    @Schema(description = "累计计量扣款合计（当前筛选范围），单位：元", example = "300000.000000")
    private BigDecimal totalDeductionAmount;

    @Schema(description = "质保金账面余额合计（当前筛选范围），单位：元", example = "200000.000000")
    private BigDecimal totalRetentionBalanceAmount;

    @Schema(description = "累计扣款与质保金余额合计（当前筛选范围），单位：元", example = "500000.000000")
    private BigDecimal totalDeductionAndRetentionAmount;

    @Schema(description = "项目总成本合计（当前筛选范围），单位：元", example = "3700000.000000")
    private BigDecimal totalCost;

    @Schema(description = "返工损失备忘额合计（当前筛选范围，不计入总成本），单位：元", example = "50000.000000")
    private BigDecimal totalReworkMemoAmount;

    @Schema(description = "返工追偿/扣款额合计（当前筛选范围，附列展示），单位：元", example = "20000.000000")
    private BigDecimal totalReworkClaimAmount;

    @Schema(description = "投入口径毛利合计（当前筛选范围），单位：元", example = "1300000.000000")
    private BigDecimal totalInvestedGrossProfit;

    @Schema(description = "含期末库存参考毛利合计（当前筛选范围），单位：元", example = "1700000.000000")
    private BigDecimal totalReferenceGrossProfitWithStock;

    @Schema(description = "甲方应收余额合计（当前筛选范围），单位：元", example = "600000.000000")
    private BigDecimal totalReceivableBalance;

    @Schema(description = "乙方应付余额合计（当前筛选范围），单位：元", example = "250000.000000")
    private BigDecimal totalPayableBalance;

    @Schema(description = "项目实收合计（当前筛选范围），单位：元", example = "3000000.000000")
    private BigDecimal totalReceivedAmount;

    @Schema(description = "项目实付合计（当前筛选范围），单位：元", example = "2000000.000000")
    private BigDecimal totalPaidAmount;

    @Schema(description = "净现金流合计（当前筛选范围），单位：元", example = "1000000.000000")
    private BigDecimal totalNetCashFlow;

    @Schema(description = "含期末库存参考毛利口径说明：非会计净利润，假定一项目一现场仓，"
            + "未扣减呆滞、施工损耗或完工余料折价")
    private String referenceGrossProfitNote;

}
