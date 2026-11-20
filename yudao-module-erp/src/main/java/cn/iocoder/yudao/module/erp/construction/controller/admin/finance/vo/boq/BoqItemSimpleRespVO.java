package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - BOQ 清单项精简 Response VO")
@Data
public class BoqItemSimpleRespVO {

    @Schema(description = "清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "内部单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "QD20261118000001")
    private String no;

    @Schema(description = "清单编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "0101")
    private String itemCode;

    @Schema(description = "清单名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "土方开挖")
    private String itemName;

    @Schema(description = "单位", example = "m3")
    private String unit;

    @Schema(description = "清单项类型：WORK/MATERIAL", example = "MATERIAL")
    private String itemType;

    @Schema(description = "材料项库存单位", example = "m3")
    private String stockUnit;

    @Schema(description = "清单数量", example = "100.000000")
    private BigDecimal quantity;

    @Schema(description = "累计计量数量", example = "60.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "剩余数量", example = "40.000000")
    private BigDecimal remainingQuantity;

    @Schema(description = "清单单价", example = "500.000000")
    private BigDecimal unitPrice;

}
