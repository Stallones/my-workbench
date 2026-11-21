package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 月度计量审定明细 Request VO")
@Data
public class MeasurementApproveItemReqVO {

    @Schema(description = "计量明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计量明细编号不能为空")
    private Long id;

    @Schema(description = "审定数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "55.000000")
    @NotNull(message = "审定数量不能为空")
    private BigDecimal approvedQuantity;

    @Schema(description = "审定单价：留空沿用申报价，0 为零价核定，负数拒绝", example = "480.000000")
    private BigDecimal approvedUnitPrice;

}
