package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 待结算台班池 Request VO")
@Data
public class MachineShiftUnsettleListReqVO {

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "供应商编号不能为空")
    private Long supplierId;

    @Schema(description = "项目编号，为空不限", example = "1024")
    private Long projectId;

    @Schema(description = "账期 YYYY-MM，为空不限", example = "2026-11")
    private String periodYm;

}
