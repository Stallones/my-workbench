package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - ERP 采购入库新增/修改 Request VO")
@Data
public class ErpPurchaseInSaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "17386")
    private Long id;

    @Schema(description = "结算账户编号", example = "31189")
    private Long accountId;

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

    @Schema(description = "入库时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "入库时间不能为空")
    private LocalDateTime inTime;

    @Schema(description = "采购订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "17386")
    @NotNull(message = "采购订单编号不能为空")
    private Long orderId;

    @Schema(description = "优惠率，百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "99.88")
    private BigDecimal discountPercent;

    @Schema(description = "优惠/抹零金额，单位：元", example = "38.50")
    private BigDecimal discountPrice;

    @Schema(description = "发票类型：NONE/NORMAL/SPECIAL；为空继承采购订单", example = "SPECIAL")
    private String invoiceType;

    @Schema(description = "收票状态：NOT_REQUIRED/UNRECEIVED/RECEIVED；为空按发票类型与号码推导", example = "UNRECEIVED")
    private String invoiceStatus;

    @Schema(description = "发票号码", example = "25112000000012345678")
    private String invoiceNo;

    @Schema(description = "开票日期", example = "2026-11-21")
    private java.time.LocalDate invoiceDate;

    @Schema(description = "发票附件地址", example = "https://www.iocoder.cn/invoice.pdf")
    private String invoiceFileUrl;

    @Schema(description = "其它金额，单位：元", example = "7127")
    private BigDecimal otherPrice;

    @Schema(description = "附件地址", example = "https://www.iocoder.cn")
    private String fileUrl;

    @Schema(description = "收据/货单图片附件列表（选填）")
    private List<String> proofImages;

    @Schema(description = "支付截图 URL 列表（采购订单审批必填）")
    private List<String> paymentProofImages;

    @Schema(description = "备注", example = "你猜")
    private String remark;

    @Schema(description = "结算方式：PAYABLE 对公应付（默认）/ PRIVATE_ADVANCE 私户垫付待报销", example = "PAYABLE")
    private String settlementMode;

    @Schema(description = "私户垫付人姓名", example = "张三")
    private String advancePayerName;

    @Schema(description = "入库清单列表")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "入库项编号", example = "11756")
        private Long id;

        @Schema(description = "采购订单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "11756")
        @NotNull(message = "采购订单项编号不能为空")
        private Long orderItemId;

        @Schema(description = "仓库编号，必须等于表头现场仓", example = "3113")
        private Long warehouseId;

        @Schema(description = "物料清单编号", example = "5001")
        private Long catalogId;

        @Schema(description = "BOQ 材料项编号（兼容保留）", example = "3113")
        private Long boqItemId;

        @Schema(description = "规格型号", example = "DN50")
        private String spec;

        @Schema(description = "单位，服务端按材料项快照，传入值忽略", example = "m3")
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
        @DecimalMin(value = "0", inclusive = false, message = "产品数量必须大于 0")
        private BigDecimal count;

        @Schema(description = "税率，百分比", example = "99.88")
        private BigDecimal taxPercent;

        @Schema(description = "备注", example = "随便")
        private String remark;

    }

}