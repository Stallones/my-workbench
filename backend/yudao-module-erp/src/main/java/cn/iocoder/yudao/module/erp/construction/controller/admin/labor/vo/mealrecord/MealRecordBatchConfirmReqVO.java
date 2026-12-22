package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - erp 餐费统计批量确认 Request VO")
@Data
public class MealRecordBatchConfirmReqVO {

    @Schema(description = "餐费记录编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择要确认的餐费记录")
    private List<Long> ids;

    @Schema(description = "汇总备注（选填）")
    private String remark;

}
