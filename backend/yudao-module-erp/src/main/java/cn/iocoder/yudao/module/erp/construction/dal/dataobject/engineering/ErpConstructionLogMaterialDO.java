package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * 施工日志材料构配件设备到货情况汇总快照 DO
 */
@TableName("erp_construction_log_material")
@KeySequence("erp_construction_log_material_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpConstructionLogMaterialDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 关联施工日志编号
     */
    private Long logId;
    /**
     * 汇总表序号
     */
    private Integer sortOrder;
    /**
     * 来源单据类型（MANUAL / OWNER_SUPPLIED_IN / PURCHASE_IN）
     */
    private String sourceBillType;
    /**
     * 来源甲供入库单编号（仅 OWNER_SUPPLIED_IN 使用，手工行可空）
     */
    private Long sourceStockInId;
    /**
     * 来源甲供入库明细编号（仅 OWNER_SUPPLIED_IN 使用，手工行可空）
     */
    private Long sourceStockInItemId;
    /**
     * 来源采购入库单编号（仅 PURCHASE_IN 使用，手工行可空）
     */
    private Long sourcePurchaseInId;
    /**
     * 来源采购入库明细编号（仅 PURCHASE_IN 使用，手工行可空）
     */
    private Long sourcePurchaseInItemId;
    /**
     * 名称
     */
    private String materialName;
    /**
     * 位号
     */
    private String positionNo;
    /**
     * 单位
     */
    private String unit;
    /**
     * 数量
     */
    private BigDecimal quantity;
    /**
     * 质量证明文件（有 / 无 / 未开箱 / /）
     */
    private String qualityCertStatus;
    /**
     * 进场日期文本（如 2025.8.16、已到货、2025.8.18 型号已变更）
     */
    private String arrivalDateText;
    /**
     * 是否日志当日到货
     */
    private Boolean isDailyArrival;
    /**
     * 是否标红加删除线
     */
    private Boolean strikethrough;
    /**
     * 备注
     */
    private String remark;
    /**
     * 可扩展可选列 JSON（如 ownerCode / spec）
     */
    private String extraFields;

}
