package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.teammember;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 班组成员 Response VO")
@Data
public class TeamMemberRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "班组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long teamId;

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long workerId;

    @Schema(description = "工人姓名", example = "张三")
    private String workerName;

    @Schema(description = "加入日期", example = "2026-11-18")
    private LocalDate joinDate;

    @Schema(description = "离开日期", example = "2027-11-18")
    private LocalDate leaveDate;

    @Schema(description = "是否班组长", example = "false")
    private Boolean isLeader;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
