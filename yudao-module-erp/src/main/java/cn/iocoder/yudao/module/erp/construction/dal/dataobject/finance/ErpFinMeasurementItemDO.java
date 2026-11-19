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
     * BOQ 清单项编号
     *
     * 关联 {@link ErpBoqItemDO#getId()}
     */
    private Long boqItemId;
    /**
     * 清单编码快照
     */
    private String itemCode;
    /**
     * 清单名称快照
     */
    private String itemName;
    /**
     * WBS 编码快照
     */
    private String wbsCode;
    /**
     * 单位快照
     */
    private String unit;
    /**
     * 申报数量
     */
    private BigDecimal declaredQuantity;
    /**
     * 审定数量
     */
    private BigDecimal approvedQuantity;
    /**
     * 单价快照
     */
    private BigDecimal unitPrice;
    /**
     * 申报金额
     */
    private BigDecimal declaredAmount;
    /**
     * 审定金额
     */
    private BigDecimal approvedAmount;
    /**
     * 备注
     */
    private String remark;

}
