package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 报销单头 DO
 *
 * payWithSalary=true 时，工人车船杂费可并入工资发放；此时不得单独付款。
 */
@TableName("erp_fin_reimburse")
@KeySequence("erp_fin_reimburse_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReimburseDO extends BaseDO {

    /**
     * 报销单编号
     */
    @TableId
    private Long id;
    /**
     * 报销单号
     */
    private String no;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 申请人类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum}
     */
    private String applicantType;
    /**
     * 申请人编号
     */
    private Long applicantId;
    /**
     * 报销日期
     */
    private LocalDate reimburseDate;
    /**
     * 报销总金额，单位：元
     */
    private BigDecimal totalAmount;
    /**
     * 审批金额，单位：元
     */
    private BigDecimal approvedAmount;
    /**
     * 冲借支金额，单位：元
     */
    private BigDecimal loanOffsetAmount;
    /**
     * 已付金额，单位：元
     */
    private BigDecimal paidAmount;
    /**
     * 是否随工资发放
     */
    private Boolean payWithSalary;
    /**
     * 关联工资单编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO#getId()}
     */
    private Long payrollId;
    /**
     * 付款单编号
     *
     * 关联 {@link ErpFinPaymentDO#getId()}
     */
    private Long paymentId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
