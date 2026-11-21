package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 定额库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EngQuotaPageReqVO extends PageParam {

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
