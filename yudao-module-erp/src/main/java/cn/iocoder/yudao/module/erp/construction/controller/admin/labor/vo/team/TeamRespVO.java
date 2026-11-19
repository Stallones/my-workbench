package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 班组 Response VO")
@Data
public class TeamRespVO {

    @Schema(description = "班组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "班组编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "T0001")
    private String no;

    @Schema(description = "班组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "木工一班")
    private String name;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "工种编号", example = "2048")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "木工")
    private String workTypeName;

    @Schema(description = "班组长工人编号", example = "4096")
    private Long leaderWorkerId;

    @Schema(description = "班组长姓名", example = "张三")
    private String leaderWorkerName;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
