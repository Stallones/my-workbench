package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 计价清单 Response VO")
@Data
public class PricingItemRespVO {

    @Schema(description = "计价清单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "业主合同/补充协议编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称")
    private String contractName;

    @Schema(description = "范围标签：CONTRACT_IN 合同内 / CONTRACT_OUT 合同外", example = "CONTRACT_IN")
    private String scopeType;

    @Schema(description = "范围标签名称", example = "合同内")
    private String scopeTypeName;

    @Schema(description = "口径模式：STANDARD 统一口径 / CUSTOM 非标", example = "STANDARD")
    private String specMode;

    @Schema(description = "口径模式名称", example = "统一口径")
    private String specModeName;

    @Schema(description = "来源合同清单项编号（仅合同内）", example = "4096")
    private Long boqItemId;

    @Schema(description = "历史定额溯源编号", example = "12")
    private Long legacyQuotaId;

    @Schema(description = "编号", example = "DY-0001")
    private String code;

    @Schema(description = "精细分类", example = "LOW_PRESSURE_PIPE")
    private String category;

    @Schema(description = "精细分类名称", example = "低压管道")
    private String categoryName;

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

    @Schema(description = "合价", example = "51.932317")
    private BigDecimal amount;

    @Schema(description = "累计已审定计量数量", example = "2.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "累计已审定计量金额", example = "10.386463")
    private BigDecimal measuredAmount;

    @Schema(description = "剩余可计量数量（仅合同内）", example = "8.000000")
    private BigDecimal remainingQuantity;

    @Schema(description = "扩展字段 1（单重(t)）")
    private String ext1;

    @Schema(description = "扩展字段 2（楼层）")
    private String ext2;

    @Schema(description = "排序号", example = "0")
    private Integer sort;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "状态名称", example = "开启")
    private String statusName;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
