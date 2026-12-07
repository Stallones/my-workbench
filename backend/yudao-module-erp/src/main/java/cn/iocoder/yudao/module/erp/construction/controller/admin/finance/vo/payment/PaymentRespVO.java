package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 付款单 Response VO")
@Data
public class PaymentRespVO {

    @Schema(description = "付款单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "付款单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "FK20261118000001")
    private String no;

    @Schema(description = "付款类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "SALARY")
    private String paymentType;

    @Schema(description = "收款对象类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    private String payeeType;

    @Schema(description = "收款对象编号", example = "2048")
    private Long payeeId;

    @Schema(description = "收款对象名称", example = "张三")
    private String payeeName;

    @Schema(description = "付款账户编号；待确认草稿可为空", example = "1024")
    private Long accountId;

    @Schema(description = "付款账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "付款方式", requiredMode = Schema.RequiredMode.REQUIRED, example = "BANK")
    private String paymentMethod;

    @Schema(description = "付款日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    private LocalDate paymentDate;

    @Schema(description = "付款总金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "状态：0 草稿，10 已审批，20 已过账，30 失败，40 已作废", example = "20")
    private Integer status;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "批次号", example = "B20261118")
    private String batchNo;

    @Schema(description = "过账时间")
    private LocalDateTime postedTime;

    @Schema(description = "出纳退回原因", example = "账户信息不符，请核对后重发")
    private String returnReason;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "付款明细")
    private List<PaymentItemRespVO> items;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
