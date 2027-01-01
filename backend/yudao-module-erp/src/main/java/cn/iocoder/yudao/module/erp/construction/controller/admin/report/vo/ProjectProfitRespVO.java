package cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目毛利报表 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ProjectProfitRespVO {

    // ========== 基础 ==========

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("项目编号")
    private Long projectId;

    @Schema(description = "项目编码", example = "PRJ20261118001")
    @ExcelProperty("项目编码")
    private String projectNo;

    @Schema(description = "项目名称", example = "某某工程")
    @ExcelProperty("项目名称")
    private String projectName;

    @Schema(description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用", example = "PROJECT")
    @ExcelProperty("项目类型")
    private String projectType;

    @Schema(description = "项目状态：0 未开工，10 在建，20 已完工，30 已结算，40 已关闭", example = "10")
    @ExcelProperty("项目状态")
    private Integer projectStatus;

    // ========== 收入侧 ==========

    @Schema(description = "业主合同额（OWNER + SUPPLEMENT 且已生效合同合计），单位：元", example = "1000000.000000")
    @ExcelProperty("业主合同额")
    private BigDecimal ownerContractAmount;

    @Schema(description = "累计审定产值（已审定计量合计），单位：元", example = "500000.000000")
    @ExcelProperty("累计审定产值")
    private BigDecimal approvedOutputAmount;

    @Schema(description = "累计计量扣款（已审定计量的 deduction_amount，含预付款/甲供材/质保金/罚款/其他五项），单位：元",
            example = "30000.000000")
    @ExcelProperty("累计计量扣款")
    private BigDecimal deductionAmount;

    @Schema(description = "质保金账面余额（质保金台账 balance_amount = retained + adjusted - released），单位：元",
            example = "20000.000000")
    @ExcelProperty("质保金账面余额")
    private BigDecimal retentionBalanceAmount;

    @Schema(description = "累计扣款与质保金余额（= deductionAmount + retentionBalanceAmount，兼容旧列），单位：元",
            example = "50000.000000")
    @ExcelProperty("累计扣款与质保金余额")
    private BigDecimal deductionAndRetentionAmount;

    // ========== 成本侧（6 类有效成本） ==========

    @Schema(description = "人工成本（LABOR），单位：元", example = "100000.000000")
    @ExcelProperty("人工成本")
    private BigDecimal laborCost;

    @Schema(description = "材料成本（MATERIAL），单位：元", example = "200000.000000")
    @ExcelProperty("材料成本")
    private BigDecimal materialCost;

    @Schema(description = "机械成本（MACHINE），单位：元", example = "50000.000000")
    @ExcelProperty("机械成本")
    private BigDecimal machineCost;

    @Schema(description = "费用成本（EXPENSE），单位：元", example = "10000.000000")
    @ExcelProperty("费用成本")
    private BigDecimal expenseCost;

    @Schema(description = "税金（TAX），单位：元", example = "5000.000000")
    @ExcelProperty("税金")
    private BigDecimal taxCost;

    @Schema(description = "其他成本（OTHER，含退货价差），单位：元", example = "5000.000000")
    @ExcelProperty("其他成本")
    private BigDecimal otherCost;

    @Schema(description = "项目总成本 = 6 类有效成本合计，单位：元", example = "370000.000000")
    @ExcelProperty("项目总成本")
    private BigDecimal totalCost;

    // ========== 毛利侧 ==========

    @Schema(description = "投入口径毛利 = 累计审定产值 - 项目总成本，单位：元", example = "130000.000000")
    @ExcelProperty("投入口径毛利")
    private BigDecimal investedGrossProfit;

    @Schema(description = "投入口径毛利率（小数口径，0.123456 表示 12.3456%）；产值为 0 时返回 null（前端显示 -）",
            example = "0.260000")
    @ExcelProperty("投入口径毛利率")
    private BigDecimal investedGrossProfitRate;

    @Schema(description = "期末在库 B 料估值 = SUM(remain_count × unit_cost_tax_incl)，A 料不估值，单位：元",
            example = "40000.000000")
    @ExcelProperty("期末在库 B 料估值")
    private BigDecimal endingStockValuation;

    @Schema(description = "含期末库存参考毛利 = 投入口径毛利 + 期末在库 B 料估值；"
            + "非会计净利润：假定一项目一现场仓，未扣减呆滞、施工损耗或完工余料折价", example = "170000.000000")
    @ExcelProperty("含期末库存参考毛利（非会计净利润；一项目一现场仓，未扣呆滞/损耗/余料折价）")
    private BigDecimal referenceGrossProfitWithStock;

    @Schema(description = "完工/结算/关闭项目仍有期末在库余料时为 true（余料预警）", example = "false")
    @ExcelProperty("完工项目余料预警")
    private Boolean leftoverStockWarning;

    // ========== 备忘列 ==========

    @Schema(description = "返工损失备忘额：非甲方原因已确认返工核算金额，不计入项目总成本", example = "5000.000000")
    @ExcelProperty("返工损失备忘额（不计入成本）")
    private BigDecimal reworkMemoAmount;

    @Schema(description = "返工追偿/扣款额：非甲方原因已确认返工已登记追偿金额，附列展示且不重复计入成本",
            example = "2000.000000")
    @ExcelProperty("返工追偿/扣款额（附列）")
    private BigDecimal reworkClaimAmount;

    // ========== 往来与资金 ==========

    @Schema(description = "甲方应收余额（status IN (0, 10) 的未收金额），单位：元", example = "60000.000000")
    @ExcelProperty("甲方应收余额")
    private BigDecimal receivableBalance;

    @Schema(description = "乙方应付余额（统一应付视图按项目聚合的净未付），单位：元", example = "25000.000000")
    @ExcelProperty("乙方应付余额")
    private BigDecimal payableBalance;

    @Schema(description = "项目实收（有效核销分配优先，无分配时回退已过账收款），单位：元", example = "300000.000000")
    @ExcelProperty("项目实收")
    private BigDecimal receivedAmount;

    @Schema(description = "项目实付（付款明细项目分摊优先，缺失时回退 item.project_id，并含历史采购付款回填），单位：元",
            example = "200000.000000")
    @ExcelProperty("项目实付")
    private BigDecimal paidAmount;

    @Schema(description = "净现金流 = 项目实收 - 项目实付，单位：元", example = "100000.000000")
    @ExcelProperty("净现金流")
    private BigDecimal netCashFlow;

    @Schema(description = "实付是否含估算口径：存在 PROPORTIONAL 分摊，或历史采购付款跨项目拆算时为 true",
            example = "false")
    @ExcelProperty("实付含跨项目估算")
    private Boolean crossProjectEstimated;

    @Schema(description = "乙方应付余额是否含跨项目按明细净额比例估算（工资/报销/机械月结）", example = "false")
    @ExcelProperty("应付含跨项目估算")
    private Boolean payableAllocationEstimated;

}
