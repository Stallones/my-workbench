package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 报销单新增/修改 Request VO")
@Data
public class ReimburseSaveReqVO {

    @Schema(description = "报销单编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "申请人类型：WORKER/TEAM/EMPLOYEE/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    @NotEmpty(message = "申请人类型不能为空")
    private String applicantType;

    @Schema(description = "申请人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "申请人编号不能为空")
    private Long applicantId;

    @Schema(description = "报销日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "报销日期不能为空")
    private LocalDate reimburseDate;

    @Schema(description = "是否随工资发放", example = "false")
    private Boolean payWithSalary;

    @Schema(description = "冲借支金额，单位：元（审批时可覆盖）", example = "0.000000")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "报销明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "报销明细不能为空")
    @Valid
    private List<ReimburseItemSaveReqVO> items;

    @Schema(description = "付款截图凭证；新增时随单落库，修改时非 null 才整体替换（null 保持原附件）")
    @Valid
    private List<ReimburseAttachmentSaveReqVO> attachments;

}
