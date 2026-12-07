package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 材料清单新增/修改 Request VO。
 *
 * 服务端固定 item_type=MATERIAL、parent_id=0、stock_unit=unit、quantity=0、unit_price=0；
 * 上述字段仅为兼容显式传参，传入非固定值时将被拒绝，不允许借此改写 WORK 清单项。
 */
@Schema(description = "管理后台 - 材料清单新增/修改 Request VO（仅 MATERIAL）")
@Data
public class MaterialItemSaveReqVO {

    @Schema(description = "清单项编号，更新时必填", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号；默认 0（项目级），可指定当前项目下的合同", example = "2048")
    private Long contractId;

    @Schema(description = "物料来源：默认 OWNER_EXTRA；采购自动沉淀为 PURCHASE", example = "OWNER_EXTRA")
    private String materialSource;

    @Schema(description = "可选：来源采购清单编号", example = "1024")
    private Long catalogId;

    @Schema(description = "清单编码，同一项目/合同下唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "0101")
    @NotEmpty(message = "清单编码不能为空")
    private String itemCode;

    @Schema(description = "清单名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "C30 混凝土")
    @NotEmpty(message = "清单名称不能为空")
    private String itemName;

    @Schema(description = "单位，材料清单固定 stock_unit = unit", requiredMode = Schema.RequiredMode.REQUIRED, example = "m3")
    private String unit;

    @Schema(description = "合同清单分类，默认 OTHER", example = "LOW_PRESSURE")
    private String category;

    @Schema(description = "表内分组", example = "一、中压碳钢电弧焊")
    private String groupName;

    @Schema(description = "配件规格", example = "C30")
    private String spec;

    @Schema(description = "材质", example = "混凝土")
    private String material;

    @Schema(description = "备用字段 1", example = "备用1")
    private String ext1;

    @Schema(description = "备用字段 2", example = "备用2")
    private String ext2;

    @Schema(description = "备用字段 3", example = "备用3")
    private String ext3;

    @Schema(description = "备用字段 4", example = "备用4")
    private String ext4;

    @Schema(description = "备用字段 5", example = "备用5")
    private String ext5;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

    // ==================== 固定值字段：仅用于显式拒绝非法传参 ====================

    @Schema(description = "父清单项编号，材料清单固定为 0", example = "0")
    private Long parentId;

    @Schema(description = "库存单位，材料清单固定等于 unit", example = "m3")
    private String stockUnit;

    @Schema(description = "清单数量，材料清单固定为 0", example = "0")
    private BigDecimal quantity;

    @Schema(description = "清单单价，材料清单固定为 0", example = "0")
    private BigDecimal unitPrice;

}
