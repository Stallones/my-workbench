package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目成员 Response VO")
@Data
public class ProjectMemberRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "用户昵称", example = "张三")
    private String userName;

    @Schema(description = "成员角色", requiredMode = Schema.RequiredMode.REQUIRED, example = "PM")
    private String roleType;

    @Schema(description = "开始日期", example = "2026-11-01")
    private LocalDate startDate;

    @Schema(description = "结束日期", example = "2027-06-30")
    private LocalDate endDate;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
