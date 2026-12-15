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

    @Schema(description = "待出纳确认付款金额，单位：元", example = "230.000000")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "占用的待确认付款单号列表", example = "[\"FK20261214000001\"]")
    private List<String> pendingPaymentNos;

    @Schema(description = "状态：0 草稿，10 已审批，20 已付款，30 已作废", example = "10")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    // ========== V52 流水账式快捷报销 ==========

    @Schema(description = "实际消费日期", example = "2025-05-11")
    private LocalDate expenseDate;

    @Schema(description = "报销人类型", example = "WORKER")
    private String claimantType;

    @Schema(description = "报销人编号", example = "2048")
    private Long claimantId;

    @Schema(description = "报销人姓名", example = "张三")
    private String claimantName;

    @Schema(description = "费用类别", example = "FUEL")
    private String expenseCategory;

    @Schema(description = "摘要/事由", example = "工程车加油")
    private String summary;

    @Schema(description = "单条报销金额", example = "200.000000")
    private BigDecimal amount;

    @Schema(description = "原私下支付方式", example = "WECHAT")
    private String originalPayChannel;

    @Schema(description = "支付截图/票据 URL 列表")
    private List<String> proofImages;

    @Schema(description = "核销方式", example = "ACCOUNT")
    private String settlementMode;

    @Schema(description = "核销结清时间")
    private LocalDateTime settledTime;

    @Schema(description = "关联采购入库单编号列表")
    private List<Long> purchaseInIds;

    @Schema(description = "关联采购入库单明细")
    private List<ReimbursePurchaseInRespVO> purchaseIns;

    @Schema(description = "报销明细")
    private List<ReimburseItemRespVO> items;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
