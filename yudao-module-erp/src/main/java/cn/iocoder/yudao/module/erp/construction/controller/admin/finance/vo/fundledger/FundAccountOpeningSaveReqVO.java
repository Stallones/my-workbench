package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 账户期初新增/修改 Request VO")
@Data
public class FundAccountOpeningSaveReqVO {

    @Schema(description = "期初编号（为空时按账户 upsert）", example = "1024")
    private Long id;

    @Schema(description = "付款账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "付款账户编号不能为空")
    private Long accountId;

    @Schema(description = "期初日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-01-01")
    @NotNull(message = "期初日期不能为空")
    private LocalDate openingDate;

    @Schema(description = "期初余额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.00")
    @NotNull(message = "期初余额不能为空")
    private BigDecimal openingBalance;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
