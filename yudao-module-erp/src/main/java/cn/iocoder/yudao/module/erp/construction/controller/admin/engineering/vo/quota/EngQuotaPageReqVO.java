package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 定额库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EngQuotaPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号", example = "2048")
    private Long contractId;

    @Schema(description = "表内分组", example = "一、拆除项目")
    private String groupName;

    @Schema(description = "关键字：定额编码/名称/规格模糊匹配", example = "拆除")
    private String keyword;

    @Schema(description = "定额编码", example = "DE20261121000001")
    private String code;

    @Schema(description = "定额项目名称", example = "碳钢管电弧焊")
    private String name;

    @Schema(description = "专业/类别", example = "管道")
    private String category;

    @Schema(description = "规格型号", example = "DN100")
    private String spec;

    @Schema(description = "材质", example = "碳钢")
    private String material;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
