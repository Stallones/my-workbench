package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 记工单 Response VO")
@Data
public class WorkLogRespVO {

    @Schema(description = "记工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "记工单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "WG20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "记工日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    private LocalDate workDate;

    @Schema(description = "天气", example = "晴")
    private String weather;

    @Schema(description = "记工员用户编号", example = "1")
    private Long recorderUserId;

    @Schema(description = "记工员姓名", example = "芋道")
    private String recorderUserName;

    @Schema(description = "状态：0 草稿，10 已确认，20 已作废", example = "10")
    private Integer status;

    @Schema(description = "合计金额，单位：元", example = "1000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "确认人用户编号", example = "2")
    private Long confirmUserId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "记工明细")
    private List<WorkLogItemRespVO> items;

    @Schema(description = "记工附件列表")
    private List<WorkLogAttachmentRespVO> attachments;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
