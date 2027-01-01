package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 项目精简 Response VO")
@Data
public class ProjectSimpleRespVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "PRJ20261118001")
    private String no;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "某某工程")
    private String name;

    @Schema(description = "项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用", example = "PROJECT")
    private String projectType;

    @Schema(description = "是否默认项目", example = "false")
    private Boolean defaultStatus;

}
