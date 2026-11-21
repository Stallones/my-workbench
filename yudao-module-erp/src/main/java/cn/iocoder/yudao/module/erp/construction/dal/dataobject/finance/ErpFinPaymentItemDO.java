package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 付款明细 DO
 *
 * bizType: PAYROLL/REIMBURSE/LOAN/SUBCONTRACT_SETTLEMENT/PREPAY/TAX/OTHER/PURCHASE_IN/PURCHASE_RETURN/MACHINE_SETTLEMENT
 * paidAmount 是本次付款前的已付；amount 是本次付款。
 * status: 0 待处理/10 成功/20 失败
 */
@TableName("erp_fin_payment_item")
@KeySequence("erp_fin_payment_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinPaymentItemDO extends BaseDO {

    /**
     * 付款明细编号
     */
    @TableId
    private Long id;
    /**
     * 付款单编号
     *
     * 关联 {@link ErpFinPaymentDO#getId()}
     */
    private Long paymentId;
    /**
     * 业务类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum}
     */
    private String bizType;
    /**
     * 业务单据编号
     */
    private Long bizId;
    /**
     * 应付金额，单位：元
     */
    private BigDecimal payableAmount;
    /**
     * 本次付款前的已付金额，单位：元
     */
    private BigDecimal paidAmount;
    /**
     * 本次付款金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 状态：0 待处理，10 成功，20 失败
     */
    private Integer status;
    /**
     * 银行流水号
     */
    private String bankTxnNo;
    /**
     * 失败原因
     */
    private String failReason;
    /**
     * 原路退回的付款明细编号
     *
     * 关联 {@link #getId()}
     */
    private Long refundOf;
    /**
     * 源单所属项目编号
     *
     * 采购入库/退货取源单 projectId；工资按 scopeType=PROJECT 取 scopeId；报销取报销单 projectId。
     */
    private Long projectId;
    /**
     * 源单号快照
     *
     * 采购入库/退货为采购单号，工资/报销/借支为对应单号。
     */
    private String bizNo;
    /**
     * 备注
     */
    private String remark;

}
