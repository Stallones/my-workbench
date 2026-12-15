package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - erp 餐费统计明细保存 Request VO")
@Data
public class MealRecordItemSaveReqVO {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "工人不能为空")
    private Long workerId;

    @Schema(description = "餐份数（默认 1）")
    @Min(value = 1, message = "餐份数不能小于 1")
    private Integer mealPortions;

    @Schema(description = "备注")
    private String remark;

}
