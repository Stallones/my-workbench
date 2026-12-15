package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - erp 餐费统计保存 Request VO")
@Data
public class MealRecordSaveReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "项目不能为空")
    private Long projectId;

    @Schema(description = "用餐日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "用餐日期不能为空")
    private LocalDate mealDate;

    @Schema(description = "餐次：LUNCH 中餐 / DINNER 晚餐", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "餐次不能为空")
    private String mealType;

    @Schema(description = "餐标单价（元/餐）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "餐标单价不能为空")
    @DecimalMin(value = "0.01", message = "餐标单价必须大于 0")
    private BigDecimal unitPrice;

    @Schema(description = "收款方名称（选填）")
    private String payeeName;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "用餐工人明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "用餐工人明细不能为空")
    @Valid
    private List<MealRecordItemSaveReqVO> items;

}
