package cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 项目成员新增/修改 Request VO")
@Data
public class ProjectMemberSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "用户编号不能为空")
    private Long userId;

    @Schema(description = "成员角色", requiredMode = Schema.RequiredMode.REQUIRED, example = "PM")
    @NotEmpty(message = "成员角色不能为空")
    private String roleType;

    @Schema(description = "开始日期", example = "2026-11-01")
    private LocalDate startDate;

    @Schema(description = "结束日期", example = "2027-06-30")
    private LocalDate endDate;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
