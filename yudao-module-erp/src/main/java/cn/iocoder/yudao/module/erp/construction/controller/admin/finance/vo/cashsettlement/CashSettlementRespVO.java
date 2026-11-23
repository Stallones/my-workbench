package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 收付款出纳池 Response VO")
@Data
public class CashSettlementRespVO {

    @Schema(description = "单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "方向：RECEIPT/PAYMENT", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "RECEIPT")
    private String direction;

    @Schema(description = "单据号", example = "SK20261118000001")
    private String no;

    @Schema(description = "业务类型", example = "PROGRESS")
    private String bizType;

    @Schema(description = "业务类型名", example = "进度款")
    private String bizTypeName;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "往来方名称", example = "某某建设集团")
    private String counterpartyName;

    @Schema(description = "源单号摘要", example = "YS20261118000001,YS20261118000002")
    private String sourceNoSummary;

    @Schema(description = "金额", example = "100000.000000")
    private BigDecimal amount;

    @Schema(description = "资金账户编号", example = "512")
    private Long accountId;

    @Schema(description = "资金账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "原始状态：收款 0/10/40；付款 0/10/20/30/40", example = "0")
    private Integer status;

    @Schema(description = "原始状态名", example = "草稿")
    private String statusName;

    @Schema(description = "统一确认状态：0 待确认，10 已确认，40 已退回/已作废", example = "0")
    private Integer confirmStatus;

    @Schema(description = "退回原因", example = "账户信息不符")
    private String returnReason;

    @Schema(description = "业务日期", example = "2026-11-18")
    private LocalDate bizDate;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "过账时间")
    private LocalDateTime postedTime;

    @Schema(description = "收款结算方式", example = "CASH")
    private String settlementType;

    @Schema(description = "付款方式", example = "BANK")
    private String paymentMethod;

    @Schema(description = "银行流水号", example = "TXN20261118001")
    private String bankTxnNo;

    @Schema(description = "资质公司扣税/税差", example = "3000.000000")
    private BigDecimal qualTaxDeductAmount;

    @Schema(description = "资质公司扣管理费/挂靠费", example = "2000.000000")
    private BigDecimal qualMgmtFeeAmount;

    @Schema(description = "收款银行实收净额", example = "95000.000000")
    private BigDecimal netCashAmount;

}
