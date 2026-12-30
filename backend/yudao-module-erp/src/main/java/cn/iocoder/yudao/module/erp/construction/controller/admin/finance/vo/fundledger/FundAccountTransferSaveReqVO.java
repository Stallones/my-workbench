package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 账户转账新增 Request VO")
@Data
public class FundAccountTransferSaveReqVO {

    @Schema(description = "转出账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "转出账户编号不能为空")
    private Long fromAccountId;

    @Schema(description = "转入账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "转入账户编号不能为空")
    private Long toAccountId;

    @Schema(description = "转账日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-19")
    @NotNull(message = "转账日期不能为空")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate transferDate;

    @Schema(description = "转账金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    @NotNull(message = "转账金额不能为空")
    private BigDecimal amount;

    @Schema(description = "转账手续费，单位：元（选填，默认 0）", example = "2.000000")
    private BigDecimal feeAmount;

    @Schema(description = "转账用途", example = "劳务费")
    @Size(max = 64, message = "转账用途长度不能超过 64 个字符")
    private String purpose;

    @Schema(description = "银行/客户方流水号", example = "CCB202612290001")
    @Size(max = 100, message = "银行流水号长度不能超过 100 个字符")
    private String bankTxnNo;

    @Schema(description = "是否跨行（不传则按双方开户行自动判断）", example = "true")
    private Boolean crossBank;

    @Schema(description = "电子回单/转账截图 URL 列表")
    private List<String> receiptUrls;

    @Schema(description = "备注", example = "备注")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
