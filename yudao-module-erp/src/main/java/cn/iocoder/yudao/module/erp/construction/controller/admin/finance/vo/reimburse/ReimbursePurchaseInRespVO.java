package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 报销关联采购入库 Response VO")
@Data
public class ReimbursePurchaseInRespVO {

    @Schema(description = "采购入库单编号", example = "1024")
    private Long purchaseInId;

    @Schema(description = "采购入库单号", example = "CGRK20261118000001")
    private String purchaseInNo;

    @Schema(description = "项目编号", example = "2048")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "供应商编号", example = "4096")
    private Long supplierId;

    @Schema(description = "供应商名称", example = "某某供应商")
    private String supplierName;

    @Schema(description = "入库时间")
    private LocalDateTime inTime;

    @Schema(description = "结算方式", example = "PRIVATE_ADVANCE")
    private String settlementMode;

    @Schema(description = "垫付人姓名", example = "张三")
    private String advancePayerName;

    @Schema(description = "含税总额", example = "1000.000000")
    private BigDecimal totalPrice;

    @Schema(description = "已付/已核销金额", example = "200.000000")
    private BigDecimal paymentPrice;

    @Schema(description = "本次关联核销金额", example = "800.000000")
    private BigDecimal amount;

    @Schema(description = "可核销余额", example = "800.000000")
    private BigDecimal remainingAmount;

}
