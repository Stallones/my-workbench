package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 月度计量 Response VO")
@Data
public class MeasurementRespVO {

    @Schema(description = "计量单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计量单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "JL20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "期间 yyyy-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "计量日期", example = "2026-11-18")
    private LocalDate measureDate;

    @Schema(description = "申报金额", example = "50000.000000")
    private BigDecimal declaredAmount;

    @Schema(description = "审定金额", example = "50000.000000")
    private BigDecimal approvedAmount;

    @Schema(description = "本月装新清单工件申报小计", example = "50000.000000")
    private BigDecimal newInstallDeclaredAmount;

    @Schema(description = "本月装新清单工件审定小计", example = "50000.000000")
    private BigDecimal newInstallApprovedAmount;

    @Schema(description = "本月旧件拆除申报小计", example = "8000.000000")
    private BigDecimal demolitionDeclaredAmount;

    @Schema(description = "本月旧件拆除审定小计", example = "8000.000000")
    private BigDecimal demolitionApprovedAmount;

    @Schema(description = "本月签证变更申报小计（可为负）", example = "10000.000000")
    private BigDecimal changeVisaDeclaredAmount;

    @Schema(description = "本月签证变更审定小计（可为负）", example = "10000.000000")
    private BigDecimal changeVisaApprovedAmount;

    @Schema(description = "本月甲方返工申报小计", example = "5000.000000")
    private BigDecimal reworkDeclaredAmount;

    @Schema(description = "本月甲方返工审定小计", example = "5000.000000")
    private BigDecimal reworkApprovedAmount;

    @Schema(description = "预付款扣回", example = "5000.000000")
    private BigDecimal deductAdvanceAmount;

    @Schema(description = "甲供材扣款", example = "3000.000000")
    private BigDecimal deductMaterialAmount;

    @Schema(description = "质保金扣款", example = "1500.000000")
    private BigDecimal deductRetentionAmount;

    @Schema(description = "罚款扣款", example = "500.000000")
    private BigDecimal deductPenaltyAmount;

    @Schema(description = "其他扣款", example = "0.000000")
    private BigDecimal deductOtherAmount;

    @Schema(description = "扣款合计", example = "10000.000000")
    private BigDecimal deductionAmount;

    @Schema(description = "计量净额", example = "40000.000000")
    private BigDecimal netAmount;

    @Schema(description = "当月质保金比率快照", example = "0.030000")
    private BigDecimal monthlyRetentionRate;

    @Schema(description = "付款计划编号", example = "16384")
    private Long paymentPlanId;

    @Schema(description = "生成的应收编号", example = "32768")
    private Long receivableId;

    @Schema(description = "材料消耗过账版本", example = "1")
    private Integer consumptionPostingVersion;

    @Schema(description = "状态：0 草稿，10 已申报，20 已审定，40 已作废", example = "20")
    private Integer status;

    @Schema(description = "提交时间")
    private LocalDateTime submitTime;

    @Schema(description = "审定时间")
    private LocalDateTime approveTime;

    @Schema(description = "审定人", example = "1")
    private Long approvedBy;

    @Schema(description = "审定意见", example = "同意")
    private String approveRemark;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "计量明细")
    private List<MeasurementItemRespVO> items;

}
