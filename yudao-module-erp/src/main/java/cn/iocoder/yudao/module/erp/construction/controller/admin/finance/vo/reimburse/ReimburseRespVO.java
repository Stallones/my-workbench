package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 报销单 Response VO")
@Data
public class ReimburseRespVO {

    @Schema(description = "报销单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "报销单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "BX20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "申请人类型：WORKER/TEAM/EMPLOYEE/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    private String applicantType;

    @Schema(description = "申请人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long applicantId;

    @Schema(description = "申请人名称", example = "张三")
    private String applicantName;

    @Schema(description = "报销日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    private LocalDate reimburseDate;

    @Schema(description = "报销总金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "200.000000")
    private BigDecimal totalAmount;

    @Schema(description = "审批金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "200.000000")
    private BigDecimal approvedAmount;

    @Schema(description = "冲借支金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.000000")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "已付金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.000000")
    private BigDecimal paidAmount;

    @Schema(description = "是否随工资发放", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean payWithSalary;

    @Schema(description = "关联工资单编号", example = "8192")
    private Long payrollId;

    @Schema(description = "付款单编号", example = "4096")
    private Long paymentId;

    @Schema(description = "状态：0 草稿，10 已审批，20 已付款，30 已作废", example = "10")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "报销明细")
    private List<ReimburseItemRespVO> items;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
