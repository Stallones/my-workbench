package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 统一应付台账 Response VO")
@Data
public class PayableRespVO {

    @Schema(description = "应付来源类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/MACHINE_SETTLEMENT/MACHINE_SHIFT", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "应付来源类型名称", example = "采购入库")
    private String sourceTypeName;

    @Schema(description = "来源单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long sourceId;

    @Schema(description = "来源单据号", example = "CGRK20261118000001")
    private String sourceNo;

    @Schema(description = "应付基准日", example = "2026-11-18")
    private LocalDate sourceDate;

    @Schema(description = "项目编号；跨项目工资/报销为空并标注估算", example = "2048")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "收款对象类型：SUPPLIER/WORKER/TEAM/EMPLOYEE/OTHER", example = "SUPPLIER")
    private String payeeType;

    @Schema(description = "收款对象编号", example = "4096")
    private Long payeeId;

    @Schema(description = "收款对象名称", example = "某某供应商")
    private String payeeName;

    @Schema(description = "应付总额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "已付/已退金额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "2000.000000")
    private BigDecimal paidAmount;

    @Schema(description = "未付余额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "8000.000000")
    private BigDecimal unpaidAmount;

    @Schema(description = "应付状态：0 未付，10 部分付款，20 已付清", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "应付状态文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "部分付款")
    private String statusName;

    @Schema(description = "项目归属是否为按源单明细占比估算", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean projectAllocationEstimated;

    @Schema(description = "采购结算方式：PAYABLE 对公应付 / PRIVATE_ADVANCE 私户垫付", example = "PRIVATE_ADVANCE")
    private String settlementMode;

    @Schema(description = "垫付人姓名（私户垫付）", example = "张三")
    private String advancePayerName;

    @Schema(description = "待出纳确认付款金额，单位：元（采购退货为负）", example = "0.000000")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "当前可发起付款金额，单位：元（采购退货为负）", example = "8000.000000")
    private BigDecimal availableAmount;

    @Schema(description = "占用的待确认付款单号列表", example = "[\"FK20261214000001\"]")
    private List<String> pendingPaymentNos;

}
