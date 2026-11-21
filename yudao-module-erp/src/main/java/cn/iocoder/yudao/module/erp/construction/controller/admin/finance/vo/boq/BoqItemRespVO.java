package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - BOQ 清单项 Response VO")
@Data
public class BoqItemRespVO {

    @Schema(description = "清单项编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "内部单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "QD20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "清单项类型：WORK/MATERIAL", example = "WORK")
    private String itemType;

    @Schema(description = "材料项库存单位", example = "m3")
    private String stockUnit;

    @Schema(description = "物料来源：CONTRACT/PURCHASE/OWNER_EXTRA", example = "OWNER_EXTRA")
    private String materialSource;

    @Schema(description = "可选：来源采购清单编号", example = "1024")
    private Long catalogId;

    @Schema(description = "合同清单分类", example = "LOW_PRESSURE")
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

    @Schema(description = "清单编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "0101")
    private String itemCode;

    @Schema(description = "清单名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "土方开挖")
    private String itemName;

    @Schema(description = "WBS 编码", example = "WBS-01")
    private String wbsCode;

    @Schema(description = "单位", example = "m3")
    private String unit;

    @Schema(description = "清单数量", example = "100.000000")
    private BigDecimal quantity;

    @Schema(description = "清单单价", example = "500.000000")
    private BigDecimal unitPrice;

    @Schema(description = "清单金额", example = "50000.000000")
    private BigDecimal amount;

    @Schema(description = "累计计量数量", example = "60.000000")
    private BigDecimal measuredQuantity;

    @Schema(description = "累计计量金额", example = "30000.000000")
    private BigDecimal measuredAmount;

    @Schema(description = "剩余数量 = 清单数量 - 累计计量数量", example = "40.000000")
    private BigDecimal remainingQuantity;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
