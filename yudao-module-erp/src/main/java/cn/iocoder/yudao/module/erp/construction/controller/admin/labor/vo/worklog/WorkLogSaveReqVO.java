package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 记工单新增/修改 Request VO")
@Data
public class WorkLogSaveReqVO {

    @Schema(description = "记工单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "记工日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "记工日期不能为空")
    private LocalDate workDate;

    @Schema(description = "天气", example = "晴")
    private String weather;

    @Schema(description = "记工员用户编号，为空时取当前登录用户", example = "1")
    private Long recorderUserId;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "记工明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    private List<WorkLogItemSaveReqVO> items;

    @Schema(description = "记工附件（如打卡合照）；新增或保存锁定时落盘，修改时非 null 才整体替换（null 保持原附件）")
    @Valid
    private List<WorkLogAttachmentSaveReqVO> attachments;

}
