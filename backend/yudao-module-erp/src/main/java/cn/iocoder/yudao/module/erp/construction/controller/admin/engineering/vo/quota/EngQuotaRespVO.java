package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 定额库 Response VO")
@Data
public class EngQuotaRespVO {

    @Schema(description = "定额编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "业主合同/补充协议编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称")
    private String contractName;

    @Schema(description = "表内分组", example = "一、拆除项目")
    private String groupName;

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

    @Schema(description = "暂估/参考工程量", example = "100.000000")
    private BigDecimal quantity;

    @Schema(description = "金额 = 暂估量 × 单价", example = "8850.000000")
    private BigDecimal amount;

    @Schema(description = "累计已审定计量数量", example = "10.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "累计已审定计量金额", example = "885.000000")
    private BigDecimal measuredAmount;

    @Schema(description = "排序号", example = "0")
    private Integer sort;

    @Schema(description = "定额来源说明", example = "2024 省安装定额")
    private String sourceDesc;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "状态名称", example = "开启")
    private String statusName;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
