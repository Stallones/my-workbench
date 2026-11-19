package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 质保金调整单 Response VO")
@Data
public class RetentionAdjustmentRespVO {

    @Schema(description = "调整单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "调整单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ZBTZ20261118000001")
    private String no;

    @Schema(description = "质保金台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long retentionId;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "调整类型：SETTLEMENT/MANUAL", example = "MANUAL")
    private String adjustmentType;

    @Schema(description = "调整日期", example = "2027-06-30")
    private LocalDate adjustmentDate;

    @Schema(description = "调整金额（正数补扣，负数退还）", example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "调整原因", example = "竣工结算多退少补")
    private String reason;

    @Schema(description = "状态：0 草稿，10 已审批，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "审批时间")
    private LocalDateTime approveTime;

    @Schema(description = "审批人", example = "1")
    private Long approvedBy;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
