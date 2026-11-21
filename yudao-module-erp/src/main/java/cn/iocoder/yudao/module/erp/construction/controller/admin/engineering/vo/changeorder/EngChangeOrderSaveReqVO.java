package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 变更签证单新增/修改 Request VO")
@Data
public class EngChangeOrderSaveReqVO {

    @Schema(description = "变更签证单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "变更类型：OWNER_CHANGE / SITE_VISA / DESIGN_CHANGE",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "OWNER_CHANGE")
    @NotEmpty(message = "变更类型不能为空")
    private String changeType;

    @Schema(description = "变更签证主题", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "新增设备基础")
    @NotEmpty(message = "变更签证主题不能为空")
    private String title;

    @Schema(description = "发生/签证日期", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11-20")
    @NotNull(message = "发生日期不能为空")
    private LocalDate occurDate;

    @Schema(description = "归属月份 YYYY-MM", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11")
    @NotEmpty(message = "归属月份不能为空")
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "归属月份格式必须为 YYYY-MM")
    private String periodYm;

    @Schema(description = "变更/签证原因及依据", example = "甲方现场指令")
    private String reason;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "变更签证明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "变更签证明细不能为空")
    @Valid
    private List<EngChangeOrderItemSaveReqVO> items;

    @Schema(description = "附件列表（整体替换）")
    @Valid
    private List<EngChangeOrderAttachmentSaveReqVO> attachments;

}
