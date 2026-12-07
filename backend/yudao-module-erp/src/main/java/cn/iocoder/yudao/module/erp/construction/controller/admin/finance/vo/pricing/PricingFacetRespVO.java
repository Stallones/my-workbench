package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 计价清单多维联动聚合元组 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PricingFacetRespVO {

    @Schema(description = "范围标签：CONTRACT_IN / CONTRACT_OUT", example = "CONTRACT_IN")
    private String scopeType;

    @Schema(description = "口径模式：STANDARD / CUSTOM", example = "STANDARD")
    private String specMode;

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

    @Schema(description = "示例编号（用于前端实时查重提示）", example = "DY-0213")
    private String sampleCode;

    @Schema(description = "该组合对应条目数", example = "12")
    private Long count;

}
