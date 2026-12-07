package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 质保金调整单新增/修改 Request VO")
@Data
public class RetentionAdjustmentSaveReqVO {

    @Schema(description = "调整单编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "质保金台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "质保金台账编号不能为空")
    private Long retentionId;

    @Schema(description = "调整类型：MANUAL 手工调整（SETTLEMENT 仅竣工结算生成）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "MANUAL")
    @NotEmpty(message = "调整类型不能为空")
    private String adjustmentType;

    @Schema(description = "调整日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-06-30")
    @NotNull(message = "调整日期不能为空")
    private LocalDate adjustmentDate;

    @Schema(description = "调整金额（正数补扣，负数退还）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    @NotNull(message = "调整金额不能为空")
    private BigDecimal amount;

    @Schema(description = "调整原因", example = "竣工结算多退少补")
    private String reason;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
