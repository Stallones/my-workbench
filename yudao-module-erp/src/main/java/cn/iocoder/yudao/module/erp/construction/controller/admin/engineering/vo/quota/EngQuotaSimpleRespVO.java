package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 定额库精简 Response VO")
@Data
public class EngQuotaSimpleRespVO {

    @Schema(description = "定额编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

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

    @Schema(description = "计量单位", example = "m")
    private String unit;

    @Schema(description = "定额参考单价", example = "88.500000")
    private BigDecimal unitPrice;

}
