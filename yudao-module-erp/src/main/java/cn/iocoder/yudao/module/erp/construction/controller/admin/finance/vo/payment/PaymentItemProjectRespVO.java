package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 付款明细项目分摊 Response VO")
@Data
public class PaymentItemProjectRespVO {

    @Schema(description = "分摊编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "付款单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long paymentId;

    @Schema(description = "付款明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long paymentItemId;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "8192")
    private Long projectId;

    @Schema(description = "分摊金额，单位：元（可为负）", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "分摊依据：EXACT 精确归属 / PROPORTIONAL 按比例分摊", requiredMode = Schema.RequiredMode.REQUIRED, example = "EXACT")
    private String allocationBasis;

}
