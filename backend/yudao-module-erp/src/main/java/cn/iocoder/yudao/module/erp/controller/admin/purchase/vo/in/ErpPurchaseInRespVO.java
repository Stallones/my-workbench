package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - ERP 采购入库 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ErpPurchaseInRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "17386")
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "入库单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "XS001")
    @ExcelProperty("入库单编号")
    private String no;

    @Schema(description = "入库状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @ExcelProperty("入库状态")
    private Integer status;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1724")
    private Long supplierId;
    @Schema(description = "供应商名称", example = "芋道")
    @ExcelProperty("供应商名称")
    private String supplierName;

    @Schema(description = "结算账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "311.89")
    @ExcelProperty("结算账户编号")
    private Long accountId;

    @Schema(description = "入库时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("入库时间")
    private LocalDateTime inTime;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;
    @Schema(description = "合同编号；项目级材料项为 0", example = "2048")
    private Long contractId;
    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;
    @Schema(description = "到场日")
    private java.time.LocalDate arrivalDate;
    @Schema(description = "车号")
    private String truckNo;
    @Schema(description = "过账版本", example = "1")
    private Integer postingVersion;
    @Schema(description = "发票类型", example = "SPECIAL")
    private String invoiceType;
    @Schema(description = "收票状态", example = "UNRECEIVED")
    private String invoiceStatus;
    @Schema(description = "发票号码", example = "25112000000012345678")
    private String invoiceNo;
    @Schema(description = "开票日期", example = "2026-11-21")
    private java.time.LocalDate invoiceDate;
    @Schema(description = "发票附件地址")
    private String invoiceFileUrl;

    @Schema(description = "采购订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "17386")
    private Long orderId;
    @Schema(description = "采购订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "XS001")
    private String orderNo;

    @Schema(description = "合计数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "15663")
    @ExcelProperty("合计数量")
    private BigDecimal totalCount;
    @Schema(description = "最终合计价格", requiredMode = Schema.RequiredMode.REQUIRED, example = "24906")
    @ExcelProperty("最终合计价格")
    private BigDecimal totalPrice;
    @Schema(description = "已付款金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "7127")
    private BigDecimal paymentPrice;

    @Schema(description = "合计产品价格，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "7127")
    private BigDecimal totalProductPrice;

    @Schema(description = "合计税额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "7127")
    private BigDecimal totalTaxPrice;

    @Schema(description = "优惠率，百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "99.88")
    private BigDecimal discountPercent;

    @Schema(description = "优惠金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "7127")
    private BigDecimal discountPrice;

    @Schema(description = "定金金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "7127")
    private BigDecimal otherPrice;

    @Schema(description = "附件地址", example = "https://www.iocoder.cn")
    @ExcelProperty("附件地址")
    private String fileUrl;

    @Schema(description = "收据/货单图片附件列表")
    private List<String> proofImages;

    @Schema(description = "支付截图 URL 列表")
    private List<String> paymentProofImages;

    @Schema(description = "备注", example = "你猜")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "结算方式：PAYABLE 对公应付 / PRIVATE_ADVANCE 私户垫付待报销", example = "PAYABLE")
    @ExcelProperty("结算方式")
    private String settlementMode;

    @Schema(description = "私户垫付人姓名", example = "张三")
    @ExcelProperty("垫付人")
    private String advancePayerName;

    @Schema(description = "已同步生成的报销单编号", example = "2048")
    private Long advanceReimburseId;

    @Schema(description = "待结清金额 = 含税总额 - 已付金额", example = "1200.000000")
    private BigDecimal remainingPayableAmount;

    @Schema(description = "创建人", example = "芋道")
    private String creator;
    @Schema(description = "创建人名称", example = "芋道")
    private String creatorName;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    @Schema(description = "入库项列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> items;

    @Schema(description = "材料信息", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("材料信息")
    private String itemNames;

    @Data
    public static class Item {

        @Schema(description = "入库项编号", example = "11756")
        private Long id;

        @Schema(description = "采购订单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "11756")
        private Long orderItemId;

        @Schema(description = "仓库编号，必须等于表头现场仓", example = "3113")
        private Long warehouseId;

        @Schema(description = "物料清单编号", example = "5001")
        private Long catalogId;

        @Schema(description = "BOQ 材料项编号（兼容保留）", example = "3113")
        private Long boqItemId;
        @Schema(description = "入库唯一标识（入库单号-物料编码）")
        private String inKey;
        @Schema(description = "材料编码")
        private String itemCode;
        @Schema(description = "材料名称")
        private String itemName;
        @Schema(description = "规格型号")
        private String spec;
        @Schema(description = "单位")
        private String unit;
        @Schema(description = "采购单价", example = "100.00")
        private BigDecimal purchasePrice;

        @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.00")
        @NotNull(message = "数量不能为空")
        private BigDecimal count;

        @Schema(description = "未税总价，单位：元")
        private BigDecimal totalPrice;

        @Schema(description = "税率，百分比", example = "99.88")
        private BigDecimal taxPercent;

        @Schema(description = "税额，单位：元", example = "100.00")
        private BigDecimal taxPrice;

        @Schema(description = "备注", example = "随便")
        private String remark;

    }

}
