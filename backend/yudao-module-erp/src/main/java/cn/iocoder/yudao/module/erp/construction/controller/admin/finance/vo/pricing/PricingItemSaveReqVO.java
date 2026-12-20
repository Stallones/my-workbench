package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 计价清单新增/修改 Request VO")
@Data
public class PricingItemSaveReqVO {

    @Schema(description = "计价清单编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "项目编号（新增必填）", example = "1024")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号（新增必填）", example = "2048")
    private Long contractId;

    @Schema(description = "范围类型：CONTRACT_IN 合同内 / CONTRACT_OUT 合同外（新增缺省 CONTRACT_OUT）", example = "CONTRACT_OUT")
    private String scopeType;

    @Schema(description = "编号（留空自动生成 JJ 流水；已被业务引用后锁定不可改）", example = "JJ20261122000001")
    private String code;

    @Schema(description = "11 大精细分类", requiredMode = Schema.RequiredMode.REQUIRED, example = "LOW_PRESSURE_PIPE")
    @NotEmpty(message = "分类不能为空")
    private String category;

    @Schema(description = "口径模式：STANDARD 统一口径 / CUSTOM 非标（为空按分类默认）", example = "STANDARD")
    private String specMode;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "无缝钢管")
    @NotEmpty(message = "名称不能为空")
    private String name;

    @Schema(description = "材质", example = "碳钢")
    private String material;

    @Schema(description = "牌号", example = "20#")
    private String materialGrade;

    @Schema(description = "连接方式", example = "电弧焊")
    private String connMethod;

    @Schema(description = "公称直径 DN", example = "15mm")
    private String dn;

    @Schema(description = "原规格说明/工作描述", example = "低压碳钢管电弧焊直径15mm内")
    private String description;

    @Schema(description = "单位（已被业务引用后锁定不可改）", example = "米")
    private String unit;

    @Schema(description = "数量（已被业务引用后锁定不可改）", example = "10.000000")
    @DecimalMin(value = "0", message = "数量不能为负")
    private BigDecimal quantity;

    @Schema(description = "单价（已被业务引用后锁定不可改）", example = "5.190000")
    @DecimalMin(value = "0", message = "单价不能为负")
    private BigDecimal unitPrice;

    @Schema(description = "排序号", example = "0")
    private Integer sort;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
