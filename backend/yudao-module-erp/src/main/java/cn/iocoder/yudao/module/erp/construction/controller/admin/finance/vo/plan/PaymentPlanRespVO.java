package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 付款计划 Response VO")
@Data
public class PaymentPlanRespVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "FKJH20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "计划阶段", requiredMode = Schema.RequiredMode.REQUIRED, example = "PROGRESS")
    private String planStage;

    @Schema(description = "计划名称", example = "主体封顶进度款")
    private String planName;

    @Schema(description = "到期日", example = "2026-12-31")
    private LocalDate dueDate;

    @Schema(description = "计划金额", example = "40000.000000")
    private BigDecimal amount;

    @Schema(description = "付款比例（小数）", example = "0.300000")
    private BigDecimal percent;

    @Schema(description = "付款条件", example = "主体结构封顶后 30 日内")
    private String paymentCondition;

    @Schema(description = "状态：0 未执行，10 已生成应收，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "生成的应收编号", example = "8192")
    private Long receivableId;

    @Schema(description = "生成的应收单号", example = "YS20261118000001")
    private String receivableNo;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
