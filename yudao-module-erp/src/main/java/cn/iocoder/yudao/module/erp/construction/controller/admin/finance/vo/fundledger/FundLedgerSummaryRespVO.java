package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 资金台账汇总 Response VO")
@Data
public class FundLedgerSummaryRespVO {

    @Schema(description = "付款账户编号（为空表示全部账户）", example = "1024")
    private Long accountId;

    @Schema(description = "付款账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "期初日期", example = "2026-01-01")
    private LocalDate openingDate;

    @Schema(description = "期初余额，单位：元", example = "10000.000000")
    private BigDecimal openingBalance;

    @Schema(description = "ERP 已审核付款合计，单位：元", example = "2000.000000")
    private BigDecimal erpPaymentAmount;

    @Schema(description = "未归属项目的历史采购付款合计，单位：元（仅项目筛选时有值）", example = "500.000000")
    private BigDecimal unattributedHistoricalPaymentAmount;

    @Schema(description = "施工业务已过账 CASH 收款合计，单位：元", example = "3000.000000")
    private BigDecimal constructionReceiptAmount;

    @Schema(description = "施工业务已过账付款合计，单位：元", example = "1000.000000")
    private BigDecimal constructionPaymentAmount;

    @Schema(description = "余额，单位：元", example = "12000.000000")
    private BigDecimal balance;

    @Schema(description = "查询开始日期", example = "2026-11-01")
    private LocalDate beginDate;

    @Schema(description = "查询结束日期", example = "2026-11-30")
    private LocalDate endDate;

}
