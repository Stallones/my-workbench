package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日计量可选甲供库存计价项 Response VO（不区分合同内外）")
@Data
public class EngDailyMeasureSelectableStockRespVO {

    @Schema(description = "计价清单项编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long pricingItemId;

    @Schema(description = "编号")
    private String code;

    @Schema(description = "11 大精细分类")
    private String category;

    @Schema(description = "口径模式：STANDARD / CUSTOM")
    private String specMode;

    @Schema(description = "名称")
    private String name;

    @Schema(description = "材质")
    private String material;

    @Schema(description = "牌号")
    private String materialGrade;

    @Schema(description = "连接方式")
    private String connMethod;

    @Schema(description = "DN")
    private String dn;

    @Schema(description = "描述/原规格")
    private String description;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "计价单价")
    private BigDecimal unitPrice;

    @Schema(description = "当前可用甲供库存")
    private BigDecimal availableStock;

}
