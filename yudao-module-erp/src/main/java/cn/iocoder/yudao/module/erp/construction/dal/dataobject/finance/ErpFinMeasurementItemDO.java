package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 月度计量明细 DO
 *
 * 单价为 BOQ 快照；declared_amount = declared_quantity × unit_price，
 * approved_amount = approved_quantity × unit_price。
 */
@TableName("erp_fin_measurement_item")
@KeySequence("erp_fin_measurement_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinMeasurementItemDO extends BaseDO {

    /**
     * 明细编号
     */
    @TableId
    private Long id;
    /**
     * 计量单编号
     *
     * 关联 {@link ErpFinMeasurementDO#getId()}
     */
    private Long measurementId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 业务分类：NEW_INSTALL / DEMOLITION / CHANGE_VISA / REWORK
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MeasurementWorkCategoryEnum}
     */
    private String workCategory;
    /**
     * 计价来源：BOQ 清单价 / QUOTA 定额价
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum}
     */
    private String pricingSource;
    /**
     * BOQ 清单项编号（定额行或纯变更行为空）
     *
     * 关联 {@link ErpBoqItemDO#getId()}
     */
    private Long boqItemId;
    /**
     * 定额编号（定额行）
     */
    private Long quotaId;
    /**
     * 统一计价清单编号（优先引用 erp_pricing_item.id）
     */
    private Long pricingItemId;
    /**
     * 定额编码快照
     */
    private String quotaCode;
    /**
     * 清单编码/定额编码快照
     */
    private String itemCode;
    /**
     * 清单名称快照
     */
    private String itemName;
    /**
     * 规格型号快照
     */
    private String spec;
    /**
     * 材质快照
     */
    private String material;
    /**
     * WBS 编码快照
     */
    private String wbsCode;
    /**
     * 单位快照
     */
    private String unit;
    /**
     * 申报数量（负变更时为负）
     */
    private BigDecimal declaredQuantity;
    /**
     * 审定数量
     */
    private BigDecimal approvedQuantity;
    /**
     * 申报单价快照
     */
    private BigDecimal unitPrice;
    /**
     * 审定单价（NULL 表示沿用申报价，0 为合法零价）
     */
    private BigDecimal approvedUnitPrice;
    /**
     * 申报金额（负变更时为负）
     */
    private BigDecimal declaredAmount;
    /**
     * 审定金额
     */
    private BigDecimal approvedAmount;
    /**
     * 来源单据类型：CHANGE_ORDER / REWORK；直接录入为空
     */
    private String sourceDocType;
    /**
     * 来源单据编号
     */
    private Long sourceDocId;
    /**
     * 来源单号快照
     */
    private String sourceDocNo;
    /**
     * 来源单据明细编号
     */
    private Long sourceDocItemId;
    /**
     * 有效占用标记：作废计量单时置 0，释放来源单全局防重
     */
    private Integer isActive;
    /**
     * 备注
     */
    private String remark;

}
