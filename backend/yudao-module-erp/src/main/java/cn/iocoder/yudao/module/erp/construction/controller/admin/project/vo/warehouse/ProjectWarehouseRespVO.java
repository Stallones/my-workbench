package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目现场仓 Response VO")
@Data
public class ProjectWarehouseRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "ERP 仓库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long warehouseId;

    @Schema(description = "ERP 仓库名称", example = "项目现场仓")
    private String warehouseName;

    @Schema(description = "是否默认仓", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean isDefault;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
