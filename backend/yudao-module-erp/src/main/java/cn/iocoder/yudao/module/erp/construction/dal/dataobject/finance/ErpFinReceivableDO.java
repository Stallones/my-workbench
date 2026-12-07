package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 应收台账 DO
 *
 * source_type: MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER；
 * status: 0 待收款 / 10 部分收款 / 20 已收清 / 40 已作废；
 * unreceived_amount = amount - received_amount。
 */
@TableName("erp_fin_receivable")
@KeySequence("erp_fin_receivable_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReceivableDO extends BaseDO {

    /**
     * 应收编号
     */
    @TableId
    private Long id;
    /**
     * 应收单号，格式 YS + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号
     */
    private Long contractId;
    /**
     * 客户编号
     */
    private Long customerId;
    /**
     * 来源类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum}
     */
    private String sourceType;
    /**
     * 来源单据编号
     *
     * MEASUREMENT 关联计量单；RETAINAGE 关联释放单；手工来源为空
     */
    private Long sourceId;
    /**
     * 来源单据号快照
     */
    private String sourceNo;
    /**
     * 应收日期
     */
    private LocalDate receivableDate;
    /**
     * 到期日
     */
    private LocalDate dueDate;
    /**
     * 到期日来源
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum}
     */
    private String dueDateSource;
    /**
     * 付款计划编号
     */
    private Long paymentPlanId;
    /**
     * 应收金额
     */
    private BigDecimal amount;
    /**
     * 已收金额
     */
    private BigDecimal receivedAmount;
    /**
     * 未收金额
     */
    private BigDecimal unreceivedAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
