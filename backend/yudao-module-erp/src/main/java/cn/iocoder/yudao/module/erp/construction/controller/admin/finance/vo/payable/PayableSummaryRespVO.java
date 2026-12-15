package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 应付汇总 Response VO")
@Data
public class PayableSummaryRespVO {

    @Schema(description = "项目编号；为空表示多项目/未归属", example = "2048")
    private Long projectId;

    @Schema(description = "项目名称；为空表示多项目/未归属", example = "某某工程")
    private String projectName;

    @Schema(description = "应付来源类型：PURCHASE_IN/PURCHASE_RETURN/PAYROLL/REIMBURSE/MACHINE_SETTLEMENT", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "应付来源类型名称", example = "采购入库")
    private String sourceTypeName;

    @Schema(description = "应付总额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "已付/已退金额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "2000.000000")
    private BigDecimal paidAmount;

    @Schema(description = "未付余额，单位：元（采购退货为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "8000.000000")
    private BigDecimal unpaidAmount;

    @Schema(description = "待出纳确认付款金额，单位：元（采购退货为负）", example = "230.000000")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "当前可发起付款金额，单位：元（采购退货为负）", example = "7770.000000")
    private BigDecimal availableAmount;

    @Schema(description = "单据数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long count;

}
