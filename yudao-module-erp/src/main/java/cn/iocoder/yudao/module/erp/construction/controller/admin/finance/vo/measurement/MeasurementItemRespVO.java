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

    @Schema(description = "BOQ 清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long boqItemId;

    @Schema(description = "清单编码快照", example = "0101")
    private String itemCode;

    @Schema(description = "清单名称快照", example = "土方开挖")
    private String itemName;

    @Schema(description = "WBS 编码快照", example = "WBS-01")
    private String wbsCode;

    @Schema(description = "单位快照", example = "m3")
    private String unit;

    @Schema(description = "单价快照", example = "500.000000")
    private BigDecimal unitPrice;

    @Schema(description = "申报数量", example = "60.000000")
    private BigDecimal declaredQuantity;

    @Schema(description = "审定数量", example = "55.000000")
    private BigDecimal approvedQuantity;

    @Schema(description = "申报金额", example = "30000.000000")
    private BigDecimal declaredAmount;

    @Schema(description = "审定金额", example = "27500.000000")
    private BigDecimal approvedAmount;

    @Schema(description = "材料消耗行")
    private List<MeasurementConsumptionRespVO> consumptions;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
