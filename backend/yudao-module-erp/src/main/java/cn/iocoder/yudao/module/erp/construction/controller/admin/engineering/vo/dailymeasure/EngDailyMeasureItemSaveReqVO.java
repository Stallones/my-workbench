package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日计量明细新增/修改 Request VO")
@Data
public class EngDailyMeasureItemSaveReqVO {

    @Schema(description = "作业分类：NEW_INSTALL 装新 / DEMOLITION 旧件拆除",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "NEW_INSTALL")
    @NotBlank(message = "作业分类不能为空")
    private String workCategory;

    @Schema(description = "来源模式：PRICING 计价清单 / CUSTOM 非标手填",
            example = "PRICING")
    private String sourceMode;

    @Schema(description = "计价清单项编号（装新必填；清单拆除必填；非标拆除为空）", example = "1024")
    private Long pricingItemId;

    @Schema(description = "计价精细分类（非标拆除可选）", example = "OTHER")
    private String category;

    @Schema(description = "编码快照（非标拆除选填）", example = "CC-001")
    private String itemCode;

    @Schema(description = "名称（非标拆除必填）", example = "旧碳钢管线拆除")
    private String itemName;

    @Schema(description = "材质（非标拆除选填）", example = "碳钢")
    private String material;

    @Schema(description = "牌号（非标拆除选填）", example = "20#")
    private String materialGrade;

    @Schema(description = "连接方式（非标拆除选填）", example = "气割")
    private String connMethod;

    @Schema(description = "DN（非标拆除选填）", example = "100mm")
    private String dn;

    @Schema(description = "规格/工作描述（非标拆除选填）", example = "旧管拆除清理")
    private String spec;

    @Schema(description = "单位（非标拆除必填）", example = "米")
    private String unit;

    @Schema(description = "当日计量数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.000000")
    @NotNull(message = "计量数量不能为空")
    @DecimalMin(value = "0.000001", message = "计量数量必须大于 0")
    private BigDecimal quantity;

    @Schema(description = "计价系数（装新固定 1；清单拆除默认 0.5，可调）", example = "0.5")
    @DecimalMin(value = "0", message = "计价系数不能为负")
    private BigDecimal priceFactor;

    @Schema(description = "单价（非标拆除必填；清单项可由原价×系数计算或微调）", example = "15.000000")
    @DecimalMin(value = "0", message = "单价不能为负")
    private BigDecimal unitPrice;

    @Schema(description = "备注", example = "三车间一层北侧")
    private String remark;

}
