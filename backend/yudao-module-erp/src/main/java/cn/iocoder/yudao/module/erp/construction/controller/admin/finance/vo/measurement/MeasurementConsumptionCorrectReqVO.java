package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 月度计量材料消耗更正 Request VO")
@Data
public class MeasurementConsumptionCorrectReqVO {

    @Schema(description = "材料消耗行编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "材料消耗行编号不能为空")
    private Long consumptionId;

    @Schema(description = "更正后的绝对消耗数量，0 表示取消该行消耗", requiredMode = Schema.RequiredMode.REQUIRED, example = "3.000000")
    @NotNull(message = "更正数量不能为空")
    @DecimalMin(value = "0", message = "更正数量不能为负")
    private BigDecimal quantity;

    @Schema(description = "指定批次明细编号；为空时按 FIFO", example = "8192")
    private Long batchItemId;

    @Schema(description = "更正原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "现场填报数量有误")
    @NotBlank(message = "更正原因不能为空")
    private String reason;

}
