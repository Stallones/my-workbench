package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.erp.construction.framework.mybatis.ErpEncryptTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 工资明细 DO（按工人 × 项目）
 *
 * workAmount=记工应发；reimburseAmount=随工资发放的工人车船报销；
 * grossAmount=workAmount+reimburseAmount；net=gross-tax-loanOffset-deduction。
 * bankName/bankAccount 是发放时快照，bankAccount 加密落库；taxType 快照工人个税口径。
 */
@TableName(value = "erp_payroll_item", autoResultMap = true)
@KeySequence("erp_payroll_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpPayrollItemDO extends BaseDO {

    /**
     * 工资明细编号
     */
    @TableId
    private Long id;
    /**
     * 工资单编号
     *
     * 关联 {@link ErpPayrollDO#getId()}
     */
    private Long payrollId;
    /**
     * 工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 班组编号
     *
     * 关联 {@link ErpTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 工种编号
     *
     * 关联 {@link ErpWorkTypeDO#getId()}
     */
    private Long workTypeId;
    /**
     * 正常工时
     */
    private BigDecimal normalHours;
    /**
     * 加班工时
     */
    private BigDecimal overtimeHours;
    /**
     * 工时金额，单位：元（= projectWorkAmount + overheadWorkAmount）
     */
    private BigDecimal workAmount;
    /**
     * 计薪方式快照：DAILY 按日记工，MONTHLY 固定月薪
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkerPayModeEnum}
     */
    private String payMode;
    /**
     * 归属真实工程项目的工费合计，单位：元
     */
    private BigDecimal projectWorkAmount;
    /**
     * 归属公司公共费用（OVERHEAD）的工费/月薪合计，单位：元
     */
    private BigDecimal overheadWorkAmount;
    /**
     * 报销并入金额，单位：元
     */
    private BigDecimal reimburseAmount;
    /**
     * 应发金额，单位：元
     */
    private BigDecimal grossAmount;
    /**
     * 借支冲销金额，单位：元
     */
    private BigDecimal loanOffsetAmount;
    /**
     * 扣款金额，单位：元
     */
    private BigDecimal deductionAmount;
    /**
     * 个税类型快照
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.TaxTypeEnum}
     */
    private String taxType;
    /**
     * 应纳税所得额，单位：元
     *
     * 按 plan 存 grossAmount（不是扣除 5000/800 后的金额）。
     */
    private BigDecimal taxableAmount;
    /**
     * 税额，单位：元
     */
    private BigDecimal taxAmount;
    /**
     * 实发金额，单位：元
     */
    private BigDecimal netAmount;
    /**
     * 开户行快照
     */
    private String bankName;
    /**
     * 开户支行全称快照
     */
    private String bankBranchName;
    /**
     * 联行号（CNAPS）快照
     */
    private String bankUnionNo;
    /**
     * 银行卡号快照（加密存储）
     */
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String bankAccount;
    /**
     * 备注
     */
    private String remark;

}
