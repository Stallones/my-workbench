package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * 报销单关联采购入库单 DO
 *
 * 关联采购入库的报销核销时只回写 erp_purchase_in.payment_price，
 * 绝不再写 erp_project_cost（材料成本已在采购入库/消耗环节核算）。
 */
@TableName("erp_fin_reimburse_purchase_in")
@KeySequence("erp_fin_reimburse_purchase_in_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReimbursePurchaseInDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 报销单编号
     */
    private Long reimburseId;
    /**
     * 采购入库单编号
     */
    private Long purchaseInId;
    /**
     * 本次核销回写供应商应付的金额
     */
    private BigDecimal amount;

}
