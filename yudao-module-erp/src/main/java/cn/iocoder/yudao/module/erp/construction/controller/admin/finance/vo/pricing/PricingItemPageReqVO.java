package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 计价清单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PricingItemPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号", example = "2048")
    private Long contractId;

    @Schema(description = "范围标签：CONTRACT_IN 合同内 / CONTRACT_OUT 合同外", example = "CONTRACT_IN")
    private String scopeType;

    @Schema(description = "口径模式：STANDARD 统一口径 / CUSTOM 非标", example = "STANDARD")
    private String specMode;

    @Schema(description = "精细分类", example = "LOW_PRESSURE_PIPE")
    private String category;

    @Schema(description = "编号", example = "DY-0001")
    private String code;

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

    @Schema(description = "关键字（匹配编号/名称/描述/材质/连接方式/DN）", example = "弯头")
    private String keyword;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
