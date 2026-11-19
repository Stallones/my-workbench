package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 月度计量明细新增/修改 Request VO")
@Data
public class MeasurementItemSaveReqVO {

    @Schema(description = "BOQ 清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "BOQ 清单项编号不能为空")
    private Long boqItemId;

    @Schema(description = "申报数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.000000")
    @NotNull(message = "申报数量不能为空")
    private BigDecimal declaredQuantity;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
