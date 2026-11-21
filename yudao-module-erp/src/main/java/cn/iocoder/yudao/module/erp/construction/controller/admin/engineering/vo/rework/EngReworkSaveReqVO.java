package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 返工单新增/修改 Request VO")
@Data
public class EngReworkSaveReqVO {

    @Schema(description = "返工单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "业主合同编号（OWNER 必填）", example = "4096")
    private Long contractId;

    @Schema(description = "责任归属：OWNER / SELF / SUPPLIER",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "OWNER")
    @NotEmpty(message = "责任归属不能为空")
    private String liabilityType;

    @Schema(description = "责任供应商编号（SUPPLIER 必填）", example = "8192")
    private Long supplierId;

    @Schema(description = "责任班组编号（SELF 可选）", example = "16384")
    private Long teamId;

    @Schema(description = "责任工人编号（SELF 可选）", example = "32768")
    private Long workerId;

    @Schema(description = "返工部位/事项标题", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "管道焊口返工")
    @NotEmpty(message = "返工标题不能为空")
    private String title;

    @Schema(description = "返工发生日期", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11-20")
    @NotNull(message = "返工发生日期不能为空")
    private LocalDate occurDate;

    @Schema(description = "归属月份 YYYY-MM", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-11")
    @NotEmpty(message = "归属月份不能为空")
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "归属月份格式必须为 YYYY-MM")
    private String periodYm;

    @Schema(description = "责任方展示名称/甲方指令人说明", example = "甲方张工")
    private String responsiblePartyName;

    @Schema(description = "返工原因与处理方案", example = "焊口未熔透，切割重焊")
    private String reason;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "返工明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "返工明细不能为空")
    @Valid
    private List<EngReworkItemSaveReqVO> items;

    @Schema(description = "附件列表（整体替换）")
    @Valid
    private List<EngReworkAttachmentSaveReqVO> attachments;

}
