package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 月度计量明细 Response VO")
@Data
public class MeasurementItemRespVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计量单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "8192")
    private Long measurementId;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "业务分类：NEW_INSTALL / DEMOLITION / CHANGE_VISA / REWORK", example = "NEW_INSTALL")
    private String workCategory;

    @Schema(description = "计价来源：BOQ / QUOTA", example = "BOQ")
    private String pricingSource;

    @Schema(description = "BOQ 清单项编号（定额/变更行为空）", example = "2048")
    private Long boqItemId;

    @Schema(description = "定额编号", example = "4096")
    private Long quotaId;

    @Schema(description = "统一计价清单编号", example = "8192")
    private Long pricingItemId;

    @Schema(description = "定额编码快照", example = "DE20261121000001")
    private String quotaCode;

    @Schema(description = "清单编码快照", example = "0101")
    private String itemCode;

    @Schema(description = "清单名称快照", example = "土方开挖")
    private String itemName;

    @Schema(description = "规格型号快照", example = "DN100")
    private String spec;

    @Schema(description = "材质快照", example = "碳钢")
    private String material;

    @Schema(description = "WBS 编码快照", example = "WBS-01")
    private String wbsCode;

    @Schema(description = "单位快照", example = "m3")
    private String unit;

    @Schema(description = "申报单价快照", example = "500.000000")
    private BigDecimal unitPrice;

    @Schema(description = "审定单价；NULL 表示沿用申报价", example = "480.000000")
    private BigDecimal approvedUnitPrice;

    @Schema(description = "申报数量（负变更时为负）", example = "60.000000")
    private BigDecimal declaredQuantity;

    @Schema(description = "审定数量", example = "55.000000")
    private BigDecimal approvedQuantity;

    @Schema(description = "申报金额（负变更时为负）", example = "30000.000000")
    private BigDecimal declaredAmount;

    @Schema(description = "审定金额", example = "27500.000000")
    private BigDecimal approvedAmount;

    @Schema(description = "来源单据类型：CHANGE_ORDER / REWORK", example = "CHANGE_ORDER")
    private String sourceDocType;

    @Schema(description = "来源单据编号", example = "8192")
    private Long sourceDocId;

    @Schema(description = "来源单号快照", example = "BG20261121000001")
    private String sourceDocNo;

    @Schema(description = "来源单据明细编号", example = "16384")
    private Long sourceDocItemId;

    @Schema(description = "材料消耗行")
    private List<MeasurementConsumptionRespVO> consumptions;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
