package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 账户余额 Response VO")
@Data
public class FundAccountBalanceRespVO {

    @Schema(description = "账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long accountId;

    @Schema(description = "账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "账户类型：PUBLIC 银行公户 / PRIVATE 私户", example = "PUBLIC")
    private String accountType;

    @Schema(description = "持有人姓名（私户）", example = "老板微信")
    private String holderName;

    @Schema(description = "期初日期", example = "2026-01-01")
    private LocalDate openingDate;

    @Schema(description = "期初余额，单位：元", example = "10000.000000")
    private BigDecimal openingBalance;

    @Schema(description = "累计流入（含转账，不含期初），单位：元", example = "6000.000000")
    private BigDecimal incomeAmount;

    @Schema(description = "累计流出（含转账），单位：元", example = "4000.000000")
    private BigDecimal expenseAmount;

    @Schema(description = "当前余额，单位：元", example = "12000.000000")
    private BigDecimal balance;

}
