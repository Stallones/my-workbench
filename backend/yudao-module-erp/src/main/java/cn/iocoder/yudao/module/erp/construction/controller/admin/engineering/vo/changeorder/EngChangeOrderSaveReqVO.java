package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 每日签证（变更签证单）新增/修改 Request VO")
@Data
public class EngChangeOrderSaveReqVO {

    @Schema(description = "签证单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "类型：默认 SITE_VISA；兼容 OWNER_CHANGE / DESIGN_CHANGE",
            example = "SITE_VISA")
    private String changeType;

    @Schema(description = "签证主题（新式每日签证留空则自动截取工作内容前 60 字）",
            example = "新增设备基础")
    private String title;

    @Schema(description = "发生/签证日期", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11-23")
    @NotNull(message = "签证日期不能为空")
    private LocalDate occurDate;

    @Schema(description = "归属月份 YYYY-MM（留空自动按签证日期生成）",
            example = "2026-11")
    @Pattern(regexp = "^$|\\d{4}-\\d{2}", message = "归属月份格式必须为 YYYY-MM")
    private String periodYm;

    @Schema(description = "每日签证工作内容（新式每日签证必填）", example = "配合三车间北侧管道拆改与支架补焊")
    private String workContent;

    @Schema(description = "工人数（主表计量优先）", example = "3")
    @DecimalMin(value = "0", message = "工人数不能为负")
    private BigDecimal workerCount;

    @Schema(description = "总工时（小时，主表计量优先）", example = "24")
    @DecimalMin(value = "0", message = "总工时不能为负")
    private BigDecimal workHours;

    @Schema(description = "工时单价（选填）", example = "50")
    @DecimalMin(value = "0", message = "工时单价不能为负")
    private BigDecimal hourlyRate;

    @Schema(description = "主表签证金额（选填，主表计量优先；3A 允许留空为 0 于月度审定定价）", example = "1200")
    private BigDecimal totalAmount;

    @Schema(description = "现场签证图片 URL 列表")
    private List<String> imageUrls;

    @Schema(description = "可选工人档案明细（仅辅助记录，主表计量优先）")
    @Valid
    private List<EngChangeOrderWorkerSaveReqVO> workers;

    @Schema(description = "变更/签证原因及依据", example = "甲方现场指令")
    private String reason;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "历史多明细列表（新式每日签证留空）")
    @Valid
    private List<EngChangeOrderItemSaveReqVO> items;

    @Schema(description = "附件列表（整体替换）")
    @Valid
    private List<EngChangeOrderAttachmentSaveReqVO> attachments;

}
