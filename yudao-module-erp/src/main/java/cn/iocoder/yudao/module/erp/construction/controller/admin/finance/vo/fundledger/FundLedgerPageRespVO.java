package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 收支明细总账分页 Response VO")
@Data
public class FundLedgerPageRespVO {

    @Schema(description = "当前页明细行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<FundLedgerLineRespVO> list;

    @Schema(description = "明细行总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long total;

    @Schema(description = "期初余额（beginDate 之前），单位：元", example = "10000.000000")
    private BigDecimal beginBalance;

    @Schema(description = "期末余额（截至 endDate），单位：元", example = "12000.000000")
    private BigDecimal endBalance;

    @Schema(description = "本期收入（不含期初/转账），单位：元", example = "5000.000000")
    private BigDecimal totalIncome;

    @Schema(description = "本期支出（不含转账），单位：元", example = "3000.000000")
    private BigDecimal totalExpense;

    @Schema(description = "本期转入（展示的转账转入行），单位：元", example = "1000.000000")
    private BigDecimal transferInAmount;

    @Schema(description = "本期转出（展示的转账转出行），单位：元", example = "1000.000000")
    private BigDecimal transferOutAmount;

    @Schema(description = "未归属项目的历史采购付款合计，单位：元（仅项目筛选时有值）", example = "500.000000")
    private BigDecimal unattributedHistoricalPaymentAmount;

    @Schema(description = "总账期末余额与各账户期末余额合计是否一致", example = "true")
    private Boolean balanced;

    @Schema(description = "校验差额（总账期末余额 - 各账户期末余额合计），单位：元", example = "0.000000")
    private BigDecimal checkDifference;

}
