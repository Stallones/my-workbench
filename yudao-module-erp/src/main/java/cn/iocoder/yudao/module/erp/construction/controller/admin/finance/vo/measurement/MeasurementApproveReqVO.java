package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 月度计量审定 Request VO")
@Data
public class MeasurementApproveReqVO {

    @Schema(description = "计量单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计量单编号不能为空")
    private Long id;

    @Schema(description = "审定明细（须与单据明细一一对应）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "审定明细不能为空")
    @Valid
    private List<MeasurementApproveItemReqVO> items;

    @Schema(description = "预付款扣回", example = "5000.000000")
    private BigDecimal deductAdvanceAmount;

    @Schema(description = "甲供材扣款", example = "3000.000000")
    private BigDecimal deductMaterialAmount;

    @Schema(description = "罚款扣款", example = "500.000000")
    private BigDecimal deductPenaltyAmount;

    @Schema(description = "其他扣款", example = "0.000000")
    private BigDecimal deductOtherAmount;

    @Schema(description = "付款计划编号，为空时按合同+PROGRESS 自动匹配", example = "16384")
    private Long paymentPlanId;

    @Schema(description = "手工到期日（无匹配付款计划时使用）", example = "2026-12-31")
    private LocalDate dueDate;

    @Schema(description = "审定意见", example = "同意")
    private String comment;

}
