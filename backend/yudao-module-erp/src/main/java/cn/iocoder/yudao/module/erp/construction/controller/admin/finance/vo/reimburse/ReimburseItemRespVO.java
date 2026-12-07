package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 报销明细 Response VO")
@Data
public class ReimburseItemRespVO {

    @Schema(description = "报销明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "报销单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long reimburseId;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "成本科目编号", example = "0")
    private Long costCodeId;

    @Schema(description = "成本科目名称", example = "人工")
    private String costCodeName;

    @Schema(description = "费用类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER_TRAVEL")
    private String expenseCategory;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "200.000000")
    private BigDecimal amount;

    @Schema(description = "税额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.000000")
    private BigDecimal taxAmount;

    @Schema(description = "发票号", example = "INV20261118001")
    private String invoiceNo;

    @Schema(description = "工人编号", example = "2048")
    private Long workerId;

    @Schema(description = "工人名称", example = "张三")
    private String workerName;

    @Schema(description = "班组编号", example = "4096")
    private Long teamId;

    @Schema(description = "班组名称", example = "一班")
    private String teamName;

    @Schema(description = "关联机械编号", example = "8192")
    private Long machineId;

    @Schema(description = "是否已显式确认覆盖机械租金含油/含修冲突", example = "false")
    private Boolean allowIncludedOverride;

    @Schema(description = "关联机械名称", example = "25T汽车吊")
    private String machineName;

    @Schema(description = "费用说明", example = "往返车费")
    private String description;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
