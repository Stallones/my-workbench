package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 质保金台账 Response VO")
@Data
public class RetentionRespVO {

    @Schema(description = "台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "台账号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ZBJ20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "质保金类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "QUALITY")
    private String retentionType;

    @Schema(description = "最终结算金额", example = "1200000.000000")
    private BigDecimal finalSettlementAmount;

    @Schema(description = "合同质保金比例", example = "0.050000")
    private BigDecimal contractRetentionRate;

    @Schema(description = "目标金额", example = "60000.000000")
    private BigDecimal targetAmount;

    @Schema(description = "累计已扣", example = "50000.000000")
    private BigDecimal retainedAmount;

    @Schema(description = "累计调整", example = "10000.000000")
    private BigDecimal adjustedAmount;

    @Schema(description = "累计已释放", example = "0.000000")
    private BigDecimal releasedAmount;

    @Schema(description = "余额", example = "60000.000000")
    private BigDecimal balanceAmount;

    @Schema(description = "状态：0 计提中，10 已结算，20 已释放完毕", example = "0")
    private Integer status;

    @Schema(description = "结算日期", example = "2027-06-30")
    private LocalDate settledDate;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
