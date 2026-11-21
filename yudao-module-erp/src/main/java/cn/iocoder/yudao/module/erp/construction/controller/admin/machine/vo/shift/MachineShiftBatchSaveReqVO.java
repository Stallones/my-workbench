package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 机械台班批量录入 Request VO")
@Data
public class MachineShiftBatchSaveReqVO {

    @Schema(description = "台班明细列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "批量录入的台班不能为空")
    @Valid
    private List<MachineShiftSaveReqVO> items;

}
