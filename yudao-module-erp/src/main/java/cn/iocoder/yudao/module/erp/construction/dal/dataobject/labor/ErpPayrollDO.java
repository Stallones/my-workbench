package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * erp 月工资单头 DO
 *
 * periodYm 形如 2026-11；taxEnabled 默认 false（个税默认不扣）。
 */
@TableName("erp_payroll")
@KeySequence("erp_payroll_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpPayrollDO extends BaseDO {

    /**
     * 工资单编号
     */
    @TableId
    private Long id;
    /**
     * 工资单号
     */
    private String no;
    /**
     * 工资月份，格式 yyyy-MM
     */
    private String periodYm;
    /**
     * 范围类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum}
     */
    private String scopeType;
    /**
     * 范围编号；scopeType=ALL 时为空
     */
    private Long scopeId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum}
     */
    private Integer status;
    /**
     * 是否扣税
     */
    private Boolean taxEnabled;
    /**
     * 正常工时合计
     */
    private BigDecimal totalNormalHours;
    /**
     * 加班工时合计
     */
    private BigDecimal totalOvertimeHours;
    /**
     * 应发合计，单位：元
     */
    private BigDecimal totalGrossAmount;
    /**
     * 税额合计，单位：元
     */
    private BigDecimal totalTaxAmount;
    /**
     * 借支冲销合计，单位：元
     */
    private BigDecimal totalLoanOffsetAmount;
    /**
     * 扣款合计，单位：元
     */
    private BigDecimal totalDeductionAmount;
    /**
     * 实发合计，单位：元
     */
    private BigDecimal totalNetAmount;
    /**
     * 已付金额，单位：元
     */
    private BigDecimal paidAmount;
    /**
     * 确认人用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long confirmUserId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 备注
     */
    private String remark;

}
