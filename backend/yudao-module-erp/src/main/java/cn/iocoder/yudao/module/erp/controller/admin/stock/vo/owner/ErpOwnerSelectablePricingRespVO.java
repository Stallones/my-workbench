package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 甲供入库可选计价清单 Response VO")
@Data
public class ErpOwnerSelectablePricingRespVO {

    @Schema(description = "计价清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long pricingItemId;

    @Schema(description = "关联合同清单项编号（合同外为 NULL）", example = "4096")
    private Long boqItemId;

    @Schema(description = "所属项目编号", example = "100")
    private Long projectId;

    @Schema(description = "业主合同编号", example = "200")
    private Long contractId;

    @Schema(description = "合同内外：CONTRACT_IN / CONTRACT_OUT", example = "CONTRACT_IN")
    private String scopeType;

    @Schema(description = "分类", example = "低压管道")
    private String category;

    @Schema(description = "物料编码", example = "DY-0001")
    private String code;

    @Schema(description = "物料名称", example = "无缝钢管")
    private String name;

    @Schema(description = "材质", example = "不锈钢")
    private String material;

    @Schema(description = "牌号", example = "316L")
    private String materialGrade;

    @Schema(description = "连接方式", example = "电弧焊")
    private String connMethod;

    @Schema(description = "公称直径 DN", example = "100mm")
    private String dn;

    @Schema(description = "规格型号快照", example = "不锈钢 · 316L · 电弧焊 · DN100mm")
    private String spec;

    @Schema(description = "计量单位", example = "米")
    private String unit;

    @Schema(description = "计价清单数量", example = "100.000000")
    private BigDecimal pricingQuantity;

    @Schema(description = "累计已审定甲供入库数量", example = "40.000000")
    private BigDecimal approvedInCount;

    @Schema(description = "描述")
    private String description;

    @Schema(description = "备注")
    private String remark;

}
