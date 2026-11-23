package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日计量明细 Response VO")
@Data
public class EngDailyMeasureItemRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "每日计量单编号")
    private Long dailyMeasureId;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "作业分类：NEW_INSTALL / DEMOLITION")
    private String workCategory;

    @Schema(description = "作业分类名称")
    private String workCategoryName;

    @Schema(description = "来源模式：PRICING / CUSTOM")
    private String sourceMode;

    @Schema(description = "计价清单项编号")
    private Long pricingItemId;

    @Schema(description = "来源 BOQ 清单项编号")
    private Long boqItemId;

    @Schema(description = "计价精细分类")
    private String category;

    @Schema(description = "编码")
    private String itemCode;

    @Schema(description = "名称")
    private String itemName;

    @Schema(description = "材质")
    private String material;

    @Schema(description = "牌号")
    private String materialGrade;

    @Schema(description = "连接方式")
    private String connMethod;

    @Schema(description = "DN")
    private String dn;

    @Schema(description = "规格/描述")
    private String spec;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "当时可用甲供库存")
    private BigDecimal availableStock;

    @Schema(description = "当前可用甲供库存")
    private BigDecimal currentStock;

    @Schema(description = "当日计量数量")
    private BigDecimal quantity;

    @Schema(description = "原计价单价")
    private BigDecimal baseUnitPrice;

    @Schema(description = "计价系数")
    private BigDecimal priceFactor;

    @Schema(description = "实际折算单价")
    private BigDecimal unitPrice;

    @Schema(description = "行金额")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

}
