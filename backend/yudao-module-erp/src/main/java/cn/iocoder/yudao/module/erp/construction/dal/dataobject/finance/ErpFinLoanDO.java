package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 借支/借款 DO
 *
 * borrowerType: WORKER/TEAM/EMPLOYEE/OTHER；借支是资产，余额不为负。
 * 余额不变式：offsetAmount + balanceAmount = amount。
 */
@TableName("erp_fin_loan")
@KeySequence("erp_fin_loan_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinLoanDO extends BaseDO {

    /**
     * 借支编号
     */
    @TableId
    private Long id;
    /**
     * 借支单号
     */
    private String no;
    /**
     * 借款人类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.BorrowerTypeEnum}
     */
    private String borrowerType;
    /**
     * 借款人编号
     *
     * 根据 borrowerType 关联工人、班组或系统用户；OTHER 可为空
     */
    private Long borrowerId;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 借款日期
     */
    private LocalDate loanDate;
    /**
     * 借款金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 已冲销金额，单位：元
     */
    private BigDecimal offsetAmount;
    /**
     * 未冲销余额，单位：元
     */
    private BigDecimal balanceAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum}
     */
    private Integer status;
    /**
     * 付款单编号
     *
     * P1b 付款模块接入
     */
    private Long paymentId;
    /**
     * 备注
     */
    private String remark;

}
