package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 应收 Response VO")
@Data
public class ReceivableRespVO {

    @Schema(description = "应收编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "应收单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "YS20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "客户名称", example = "某某建设集团")
    private String customerName;

    @Schema(description = "来源类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "MEASUREMENT")
    private String sourceType;

    @Schema(description = "来源单据编号", example = "8192")
    private Long sourceId;

    @Schema(description = "来源单据号", example = "JL20261118000001")
    private String sourceNo;

    @Schema(description = "应收日期", example = "2026-11-18")
    private LocalDate receivableDate;

    @Schema(description = "到期日", example = "2026-12-18")
    private LocalDate dueDate;

    @Schema(description = "到期日来源：PLAN/TERMS/MANUAL", example = "TERMS")
    private String dueDateSource;

    @Schema(description = "付款计划编号", example = "16384")
    private Long paymentPlanId;

    @Schema(description = "应收金额", example = "40000.000000")
    private BigDecimal amount;

    @Schema(description = "已收金额", example = "0.000000")
    private BigDecimal receivedAmount;

    @Schema(description = "未收金额", example = "40000.000000")
    private BigDecimal unreceivedAmount;

    @Schema(description = "待出纳确认收款金额", example = "10000.000000")
    private BigDecimal pendingReceiptAmount;

    @Schema(description = "当前可发起收款金额", example = "30000.000000")
    private BigDecimal availableAmount;

    @Schema(description = "占用的待确认收款单号列表", example = "[\"SK20261214000001\"]")
    private List<String> pendingReceiptNos;

    @Schema(description = "状态：0 待收款，10 部分收款，20 已收清，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
