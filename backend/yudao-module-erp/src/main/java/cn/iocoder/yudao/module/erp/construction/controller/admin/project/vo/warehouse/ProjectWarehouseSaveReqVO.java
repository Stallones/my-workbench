package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 项目现场仓新增/修改 Request VO")
@Data
public class ProjectWarehouseSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "ERP 仓库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "ERP 仓库编号不能为空")
    private Long warehouseId;

    @Schema(description = "是否默认仓", example = "true")
    private Boolean isDefault;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
