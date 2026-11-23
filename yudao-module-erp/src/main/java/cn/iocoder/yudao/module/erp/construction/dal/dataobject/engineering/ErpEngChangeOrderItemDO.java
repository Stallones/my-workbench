package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 变更签证明细 DO
 *
 * 行金额带符号：amount = direction * round(quantity * unit_price, 2)；
 * pricing_source=BOQ 时快照合同清单，QUOTA 时快照企业定额库。
 */
@TableName("erp_eng_change_order_item")
@KeySequence("erp_eng_change_order_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngChangeOrderItemDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 变更签证单编号
     */
    private Long changeOrderId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 增减方向：1 增项 / -1 核减
     */
    private Integer direction;
    /**
     * 计价来源：BOQ / QUOTA
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MeasurementPricingSourceEnum}
     */
    private String pricingSource;
    /**
     * BOQ 清单项编号（BOQ 时必填）
     */
    private Long boqItemId;
    /**
     * 定额编号（QUOTA 时必填）
     */
    private Long quotaId;
    /**
     * 统一计价清单编号
     */
    private Long pricingItemId;
    /**
     * 清单编码/定额编码快照
     */
    private String itemCode;
    /**
     * 工件/工作名称
     */
    private String itemName;
    /**
     * 规格型号
     */
    private String spec;
    /**
     * 材质
     */
    private String material;
    /**
     * 单位
     */
    private String unit;
    /**
     * 变更工程量绝对值（> 0）
     */
    private BigDecimal quantity;
    /**
     * 单价（>= 0）
     */
    private BigDecimal unitPrice;
    /**
     * 带符号金额
     */
    private BigDecimal amount;
    /**
     * 备注
     */
    private String remark;

}
