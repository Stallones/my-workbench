package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - ERP 采购订单新增/修改 Request VO")
@Data
public class ErpPurchaseOrderSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "17386")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号；项目级材料项可为 0", example = "2048")
    private Long contractId;

    @Schema(description = "现场仓编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "现场仓编号不能为空")
    private Long warehouseId;

    @Schema(description = "到场日")
    private java.time.LocalDate arrivalDate;

    @Schema(description = "车号")
    private String truckNo;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1724")
    @NotNull(message = "供应商编号不能为空")
    private Long supplierId;

    @Schema(description = "结算账户编号", example = "31189")
    private Long accountId;

    @Schema(description = "采购时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "采购时间不能为空")
    private LocalDateTime orderTime;

    @Schema(description = "优惠率，百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "99.88")
    private BigDecimal discountPercent;

    @Schema(description = "优惠/抹零金额，单位：元", example = "38.50")
    private BigDecimal discountPrice;

    @Schema(description = "发票类型：NONE/NORMAL/SPECIAL", example = "SPECIAL")
    private String invoiceType;

    @Schema(description = "默认税率，百分比", example = "13")
    private BigDecimal defaultTaxPercent;

    @Schema(description = "定金金额，单位：元", example = "7127")
    private BigDecimal depositPrice;

    @Schema(description = "附件地址", example = "https://www.iocoder.cn")
    private String fileUrl;

    @Schema(description = "收据/货单图片附件列表（选填）")
    private List<String> proofImages;

    @Schema(description = "支付截图 URL 列表（采购订单审批必填）")
    private List<String> paymentProofImages;

    @Schema(description = "备注", example = "你猜")
    private String remark;

    @Schema(description = "订单清单列表")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "订单项编号", example = "11756")
        private Long id;

        @Schema(description = "BOQ 材料项编号；为空时按名称/规格/单位自动匹配或创建项目级 MATERIAL", example = "3113")
        private Long boqItemId;

        @Schema(description = "采购清单编号；为空表示手填新辅材", example = "1024")
        private Long catalogId;

        @Schema(description = "材料分类", example = "OTHER")
        private String category;

        @Schema(description = "材料名称", example = "焊条")
        private String itemName;

        @Schema(description = "规格型号", example = "J422 φ3.2")
        private String spec;

        @Schema(description = "单位", example = "kg")
        private String unit;

        @Schema(description = "采购单价", example = "100.00")
        private BigDecimal purchasePrice;

        @Schema(description = "产品编号（旧口径，兼容保留）", example = "3113")
        private Long productId;

        @Schema(description = "产品单位单位（旧口径，兼容保留）", example = "3113")
        private Long productUnitId;

        @Schema(description = "产品单价（旧口径，兼容保留）", example = "100.00")
        private BigDecimal productPrice;

        @Schema(description = "产品数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.00")
        @NotNull(message = "产品数量不能为空")
        private BigDecimal count;

        @Schema(description = "税率，百分比", example = "99.88")
        private BigDecimal taxPercent;

        @Schema(description = "备注", example = "随便")
        private String remark;

    }

}