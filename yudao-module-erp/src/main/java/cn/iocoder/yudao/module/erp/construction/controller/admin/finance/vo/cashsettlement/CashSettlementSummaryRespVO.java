package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 收付款出纳池汇总 Response VO")
@Data
public class CashSettlementSummaryRespVO {

    @Schema(description = "待确认收款笔数", example = "3")
    private Long pendingReceiptCount;

    @Schema(description = "待确认收款金额", example = "300000.000000")
    private BigDecimal pendingReceiptAmount;

    @Schema(description = "待确认付款笔数", example = "2")
    private Long pendingPaymentCount;

    @Schema(description = "待确认付款金额", example = "120000.000000")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "今日已确认收款笔数", example = "1")
    private Long todayReceiptCount;

    @Schema(description = "今日已确认收款金额", example = "95000.000000")
    private BigDecimal todayReceiptAmount;

    @Schema(description = "今日已确认付款笔数", example = "1")
    private Long todayPaymentCount;

    @Schema(description = "今日已确认付款金额", example = "80000.000000")
    private BigDecimal todayPaymentAmount;

}
