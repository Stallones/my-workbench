package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 付款计划新增/修改 Request VO")
@Data
public class PaymentPlanSaveReqVO {

    @Schema(description = "计划编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "计划单号，后端自动生成，传入值会被忽略", example = "FKJH20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "计划阶段：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "PROGRESS")
    @NotEmpty(message = "计划阶段不能为空")
    private String planStage;

    @Schema(description = "计划名称", example = "主体封顶进度款")
    private String planName;

    @Schema(description = "到期日", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-31")
    @NotNull(message = "到期日不能为空")
    private LocalDate dueDate;

    @Schema(description = "计划金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "40000.000000")
    @NotNull(message = "计划金额不能为空")
    private BigDecimal amount;

    @Schema(description = "付款比例（小数，0.3 = 30%）", example = "0.300000")
    private BigDecimal percent;

    @Schema(description = "付款条件", example = "主体结构封顶后 30 日内")
    private String paymentCondition;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
