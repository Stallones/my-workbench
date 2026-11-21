package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 付款单新增/修改 Request VO")
@Data
public class PaymentSaveReqVO {

    @Schema(description = "付款单编号", example = "1024")
    private Long id;

    @Schema(description = "付款类型：SALARY/REIMBURSE/LOAN/SUBCONTRACT/PREPAY/TAX/OTHER/PURCHASE/MACHINE", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE")
    @NotEmpty(message = "付款类型不能为空")
    private String paymentType;

    @Schema(description = "收款对象类型：WORKER/TEAM/EMPLOYEE/SUPPLIER/SUBCONTRACTOR/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    @NotEmpty(message = "收款对象类型不能为空")
    private String payeeType;

    @Schema(description = "收款对象编号", example = "2048")
    private Long payeeId;

    @Schema(description = "付款账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "付款账户编号不能为空")
    private Long accountId;

    @Schema(description = "付款方式：BANK/CASH/WECHAT/ALIPAY/OTHER", example = "BANK")
    private String paymentMethod;

    @Schema(description = "付款日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "付款日期不能为空")
    private LocalDate paymentDate;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "批次号", example = "B20261118")
    private String batchNo;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "付款明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "付款明细不能为空")
    @Valid
    private List<PaymentItemSaveReqVO> items;

}
