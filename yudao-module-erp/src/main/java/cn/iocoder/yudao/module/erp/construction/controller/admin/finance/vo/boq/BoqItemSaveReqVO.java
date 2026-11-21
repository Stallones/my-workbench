package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - BOQ 清单项新增/修改 Request VO")
@Data
public class BoqItemSaveReqVO {

    @Schema(description = "清单项编号", example = "1024")
    private Long id;

    @Schema(description = "内部单号，后端自动生成，传入值会被忽略", example = "QD20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号；MATERIAL 允许 0（项目级材料项）", example = "2048")
    private Long contractId;

    @Schema(description = "清单项类型：WORK 工作项 / MATERIAL 材料项，默认 WORK", example = "WORK")
    private String itemType;

    @Schema(description = "材料项库存单位，P1 必须等于 unit", example = "m3")
    private String stockUnit;

    @Schema(description = "物料来源：CONTRACT/PURCHASE/OWNER_EXTRA；WORK 固定 CONTRACT", example = "OWNER_EXTRA")
    private String materialSource;

    @Schema(description = "可选：来源采购清单编号", example = "1024")
    private Long catalogId;

    @Schema(description = "合同清单分类，默认 OTHER", example = "LOW_PRESSURE")
    private String category;

    @Schema(description = "表内分组，如「一、中压碳钢电弧焊」", example = "一、中压碳钢电弧焊")
    private String groupName;

    @Schema(description = "配件规格", example = "低压碳钢管电弧焊直径15mm内")
    private String spec;

    @Schema(description = "材质", example = "20#")
    private String material;

    @Schema(description = "备用字段 1（设备类为单重(t)）", example = "0.24")
    private String ext1;

    @Schema(description = "备用字段 2（设备类为楼层）", example = "3")
    private String ext2;

    @Schema(description = "备用字段 3", example = "备用3")
    private String ext3;

    @Schema(description = "备用字段 4", example = "备用4")
    private String ext4;

    @Schema(description = "备用字段 5", example = "备用5")
    private String ext5;

    @Schema(description = "父清单项编号，0 表示根", example = "0")
    private Long parentId;

    @Schema(description = "清单编码，同一合同下唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "0101")
    @NotEmpty(message = "清单编码不能为空")
    private String itemCode;

    @Schema(description = "清单名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "土方开挖")
    @NotEmpty(message = "清单名称不能为空")
    private String itemName;

    @Schema(description = "WBS 编码", example = "WBS-01")
    private String wbsCode;

    @Schema(description = "单位", example = "m3")
    private String unit;

    @Schema(description = "清单数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.000000")
    @NotNull(message = "清单数量不能为空")
    private BigDecimal quantity;

    @Schema(description = "清单单价", requiredMode = Schema.RequiredMode.REQUIRED, example = "500.000000")
    @NotNull(message = "清单单价不能为空")
    private BigDecimal unitPrice;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
