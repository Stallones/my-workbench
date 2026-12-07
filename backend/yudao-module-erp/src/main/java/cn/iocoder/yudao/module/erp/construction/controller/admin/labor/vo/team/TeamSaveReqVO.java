package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 班组新增/修改 Request VO")
@Data
public class TeamSaveReqVO {

    @Schema(description = "班组编号", example = "1024")
    private Long id;

    @Schema(description = "班组编码，后端自动生成，传入值会被忽略", example = "BZ20261118000001")
    private String no;

    @Schema(description = "班组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "木工一班")
    @NotEmpty(message = "班组名称不能为空")
    private String name;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "工种编号", example = "2048")
    private Long workTypeId;

    @Schema(description = "班组长工人编号", example = "4096")
    private Long leaderWorkerId;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
