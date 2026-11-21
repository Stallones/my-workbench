package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 定额库新增/修改 Request VO")
@Data
public class EngQuotaSaveReqVO {

    @Schema(description = "定额编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号（新录入必填；历史通用定额为 0）", example = "1024")
    private Long projectId;

    @Schema(description = "业主合同/补充协议编号（新录入必填；历史通用定额为 0）", example = "2048")
    private Long contractId;

    @Schema(description = "表内分组", example = "一、拆除项目")
    private String groupName;

    @Schema(description = "定额编码，留空自动生成 DE 流水", example = "DE20261121000001")
    private String code;

    @Schema(description = "定额项目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "碳钢管电弧焊")
    @NotEmpty(message = "定额项目名称不能为空")
    private String name;

    @Schema(description = "专业/类别（复用 erp_boq_category）", example = "LOW_PRESSURE")
    private String category;

    @Schema(description = "规格型号", example = "DN100")
    private String spec;

    @Schema(description = "材质", example = "碳钢")
    private String material;

    @Schema(description = "计量单位", example = "m")
    private String unit;

    @Schema(description = "定额参考单价", example = "88.500000")
    @DecimalMin(value = "0", message = "定额单价不能为负")
    private BigDecimal unitPrice;

    @Schema(description = "暂估/参考工程量", example = "100.000000")
    @DecimalMin(value = "0", message = "暂估工程量不能为负")
    private BigDecimal quantity;

    @Schema(description = "排序号", example = "0")
    private Integer sort;

    @Schema(description = "定额来源说明", example = "2024 省安装定额")
    private String sourceDesc;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
