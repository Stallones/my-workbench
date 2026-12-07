package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 报销明细新增/修改 Request VO")
@Data
public class ReimburseItemSaveReqVO {

    @Schema(description = "项目编号（跨项目分摊时必填；为空时取单头项目）", example = "1024")
    private Long projectId;

    @Schema(description = "成本科目编号，0 表示未指定", example = "0")
    private Long costCodeId;

    @Schema(description = "费用类型：WORKER_TRAVEL/TRAVEL/MEAL/HOTEL/MATERIAL_MISC/MISC", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER_TRAVEL")
    @NotEmpty(message = "费用类型不能为空")
    private String expenseCategory;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "200.00")
    @NotNull(message = "金额不能为空")
    private BigDecimal amount;

    @Schema(description = "税额，单位：元", example = "0.00")
    private BigDecimal taxAmount;

    @Schema(description = "发票号", example = "INV20261118001")
    private String invoiceNo;

    @Schema(description = "工人编号（工人车船杂费必填）", example = "2048")
    private Long workerId;

    @Schema(description = "班组编号", example = "4096")
    private Long teamId;

    @Schema(description = "关联机械编号（油料/维修报销可选，null 表示公共/未指定机械）", example = "8192")
    private Long machineId;

    @Schema(description = "含油/含修冲突时是否显式覆盖", example = "false")
    private Boolean allowIncludedOverride;

    @Schema(description = "费用说明", example = "往返车费")
    private String description;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
