package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 计价清单精简列表 Response VO")
@Data
public class PricingItemSimpleRespVO {

    @Schema(description = "计价清单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "范围标签：CONTRACT_IN / CONTRACT_OUT", example = "CONTRACT_IN")
    private String scopeType;

    @Schema(description = "口径模式：STANDARD / CUSTOM", example = "STANDARD")
    private String specMode;

    @Schema(description = "来源合同清单项编号（仅合同内）", example = "4096")
    private Long boqItemId;

    @Schema(description = "历史定额溯源编号", example = "12")
    private Long legacyQuotaId;

    @Schema(description = "编号", example = "DY-0001")
    private String code;

    @Schema(description = "精细分类", example = "LOW_PRESSURE_PIPE")
    private String category;

    @Schema(description = "名称", example = "无缝钢管")
    private String name;

    @Schema(description = "材质", example = "碳钢")
    private String material;

    @Schema(description = "牌号", example = "20#")
    private String materialGrade;

    @Schema(description = "连接方式", example = "电弧焊")
    private String connMethod;

    @Schema(description = "公称直径 DN", example = "15mm")
    private String dn;

    @Schema(description = "描述/原规格说明", example = "无缝管-低压碳钢管电弧焊直径15mm内")
    private String description;

    @Schema(description = "单位", example = "米")
    private String unit;

    @Schema(description = "数量", example = "10.000000")
    private BigDecimal quantity;

    @Schema(description = "单价", example = "5.193232")
    private BigDecimal unitPrice;

    @Schema(description = "累计已审定计量数量", example = "2.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "剩余可计量数量（仅合同内有上限）", example = "8.000000")
    private BigDecimal remainingQuantity;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
