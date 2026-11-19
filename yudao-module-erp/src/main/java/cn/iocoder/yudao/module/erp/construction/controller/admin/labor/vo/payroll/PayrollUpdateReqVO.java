package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 工资单更新 Request VO")
@Data
public class PayrollUpdateReqVO {

    @Schema(description = "工资单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "工资单编号不能为空")
    private Long id;

    @Schema(description = "是否扣税", example = "true")
    private Boolean taxEnabled;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "工资明细更新项")
    @Valid
    private List<PayrollItemUpdateReqVO> items;

}
