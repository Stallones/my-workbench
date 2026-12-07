package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 甲方对账明细 DO
 *
 * biz_type: CONTRACT/MEASUREMENT/INVOICE/RECEIPT/ADJUSTMENT；
 * direction: 1 增加应收 / -1 减少应收 / 0 仅备注；
 * difference_amount = our_amount - their_amount。
 */
@TableName("erp_fin_reconciliation_item")
@KeySequence("erp_fin_reconciliation_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReconciliationItemDO extends BaseDO {

    /**
     * 明细编号
     */
    @TableId
    private Long id;
    /**
     * 对账编号
     *
     * 关联 {@link ErpFinReconciliationDO#getId()}
     */
    private Long reconciliationId;
    /**
     * 业务类型
     */
    private String bizType;
    /**
     * 业务单据编号
     */
    private Long bizId;
    /**
     * 业务单据号快照
     */
    private String bizNo;
    /**
     * 业务日期
     */
    private LocalDate bizDate;
    /**
     * 方向：1 / -1 / 0
     */
    private Integer direction;
    /**
     * 我方金额
     */
    private BigDecimal ourAmount;
    /**
     * 甲方金额
     */
    private BigDecimal theirAmount;
    /**
     * 差异
     */
    private BigDecimal differenceAmount;
    /**
     * 说明
     */
    private String description;
    /**
     * 备注
     */
    private String remark;

}
