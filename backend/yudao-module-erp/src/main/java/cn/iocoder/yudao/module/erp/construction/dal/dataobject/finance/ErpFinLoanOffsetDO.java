package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 借支冲销明细 DO
 *
 * bizType: PAYROLL/REIMBURSE/CASH_REPAY/OTHER；同一借款对同一业务单据只冲一次。
 */
@TableName("erp_fin_loan_offset")
@KeySequence("erp_fin_loan_offset_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinLoanOffsetDO extends BaseDO {

    /**
     * 冲销编号
     */
    @TableId
    private Long id;
    /**
     * 借支编号
     *
     * 关联 {@link ErpFinLoanDO#getId()}
     */
    private Long loanId;
    /**
     * 业务类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.LoanOffsetBizTypeEnum}
     */
    private String bizType;
    /**
     * 业务单据编号
     */
    private Long bizId;
    /**
     * 冲销金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 冲销日期
     */
    private LocalDate offsetDate;
    /**
     * 备注
     */
    private String remark;

}
