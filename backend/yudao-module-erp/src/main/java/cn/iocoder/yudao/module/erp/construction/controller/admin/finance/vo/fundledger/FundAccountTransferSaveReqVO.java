package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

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

    @Schema(description = "备注", example = "备注")
    private String remark;

}
