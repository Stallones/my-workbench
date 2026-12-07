package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 付款单头 DO
 *
 * paymentType: SALARY/REIMBURSE/LOAN/SUBCONTRACT/PREPAY/TAX/OTHER/PURCHASE/MACHINE
 * status: 0 草稿/10 已审批/20 已过账/30 失败/40 作废
 */
@TableName("erp_fin_payment")
@KeySequence("erp_fin_payment_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinPaymentDO extends BaseDO {

    /**
     * 付款单编号
     */
    @TableId
    private Long id;
    /**
     * 付款单号
     */
    private String no;
    /**
     * 付款类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum}
     */
    private String paymentType;
    /**
     * 收款对象类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum}
     */
    private String payeeType;
    /**
     * 收款对象编号
     */
    private Long payeeId;
    /**
     * 付款账户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO#getId()}
     */
    private Long accountId;
    /**
     * 付款方式
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PaymentMethodEnum}
     */
    private String paymentMethod;
    /**
     * 付款日期
     */
    private LocalDate paymentDate;
    /**
     * 付款总金额，单位：元
     */
    private BigDecimal totalAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum}
     */
    private Integer status;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 批次号
     */
    private String batchNo;
    /**
     * 过账时间
     */
    private LocalDateTime postedTime;
    /**
     * 出纳退回原因
     */
    private String returnReason;
    /**
     * 备注
     */
    private String remark;

}
