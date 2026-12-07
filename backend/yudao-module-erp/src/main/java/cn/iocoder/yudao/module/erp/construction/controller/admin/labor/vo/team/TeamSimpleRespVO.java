package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 班组精简 Response VO")
@Data
public class TeamSimpleRespVO {

    @Schema(description = "班组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "班组编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "T0001")
    private String no;

    @Schema(description = "班组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "木工一班")
    private String name;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "工种编号", example = "2048")
    private Long workTypeId;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

}
