package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - ERP 采购入库登记收票 Request VO")
@Data
public class ErpPurchaseInRegisterInvoiceReqVO {

    @Schema(description = "入库单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "入库单编号不能为空")
    private Long id;

    @Schema(description = "发票类型：NORMAL/SPECIAL；为空沿用当前类型（无票时默认普票）", example = "SPECIAL")
    private String invoiceType;

    @Schema(description = "收票状态；为空按发票号码推导", example = "RECEIVED")
    private String invoiceStatus;

    @Schema(description = "发票号码", example = "25112000000012345678")
    private String invoiceNo;

    @Schema(description = "开票日期", example = "2026-11-21")
    private LocalDate invoiceDate;

    @Schema(description = "发票附件地址", example = "https://www.iocoder.cn/invoice.pdf")
    private String invoiceFileUrl;

}
