package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 账户转账 Response VO")
@Data
public class FundAccountTransferRespVO {

    @Schema(description = "转账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "转账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ZZ20261119000001")
    private String no;

    @Schema(description = "转出账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long fromAccountId;

    @Schema(description = "转出账户名称", example = "基本户")
    private String fromAccountName;

    @Schema(description = "转出账户类型：PUBLIC / PRIVATE", example = "PUBLIC")
    private String fromAccountType;

    @Schema(description = "付款方开户户名快照")
    private String fromAccountHolderName;

    @Schema(description = "付款方银行账号快照")
    private String fromBankAccountNo;

    @Schema(description = "付款方开户银行快照")
    private String fromBankName;

    @Schema(description = "付款方开户支行快照")
    private String fromBankBranchName;

    @Schema(description = "付款方开户省份快照")
    private String fromBankProvince;

    @Schema(description = "付款方开户城市快照")
    private String fromBankCity;

    @Schema(description = "付款方联行号快照")
    private String fromBankUnionNo;

    @Schema(description = "转入账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long toAccountId;

    @Schema(description = "转入账户名称", example = "备用金")
    private String toAccountName;

    @Schema(description = "转入账户类型：PUBLIC / PRIVATE", example = "PRIVATE")
    private String toAccountType;

    @Schema(description = "收款方开户户名快照")
    private String toAccountHolderName;

    @Schema(description = "收款方银行账号快照")
    private String toBankAccountNo;

    @Schema(description = "收款方开户银行快照")
    private String toBankName;

    @Schema(description = "收款方开户支行快照")
    private String toBankBranchName;

    @Schema(description = "收款方开户省份快照")
    private String toBankProvince;

    @Schema(description = "收款方开户城市快照")
    private String toBankCity;

    @Schema(description = "收款方联行号快照")
    private String toBankUnionNo;

    @Schema(description = "转账日期", example = "2026-11-19")
    private LocalDate transferDate;

    @Schema(description = "转账金额，单位：元", example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "转账手续费，单位：元", example = "2.000000")
    private BigDecimal feeAmount;

    @Schema(description = "转账用途", example = "劳务费")
    private String purpose;

    @Schema(description = "银行/客户方流水号", example = "CCB202612290001")
    private String bankTxnNo;

    @Schema(description = "是否跨行：false 同行 / true 跨行")
    private Boolean crossBank;

    @Schema(description = "电子回单/转账截图 URL 列表")
    private List<String> receiptUrls;

    @Schema(description = "状态：10 已生效 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
