package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - ERP 采购入库票税汇总 Response VO")
@Data
public class ErpPurchaseInInvoiceSummaryRespVO {

    @Schema(description = "已审核入库单含税总额", example = "10000")
    private BigDecimal totalAmount;

    @Schema(description = "专票可抵扣进项税合计", example = "1150.44")
    private BigDecimal deductibleTax;

    @Schema(description = "待收票金额", example = "3000")
    private BigDecimal pendingInvoiceAmount;

}
