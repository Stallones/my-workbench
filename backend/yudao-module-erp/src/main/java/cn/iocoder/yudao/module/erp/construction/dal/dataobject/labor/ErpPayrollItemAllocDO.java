package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 工资明细项目拆解子表 DO（按明细 × 项目 × 来源唯一）
 *
 * 注意：数据库中的 active_ref 为 GENERATED ALWAYS AS STORED 生成列，DO 不定义该字段。
 */
@TableName(value = "erp_payroll_item_alloc", autoResultMap = true)
@KeySequence("erp_payroll_item_alloc_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpPayrollItemAllocDO extends BaseDO {

    /**
     * 拆解编号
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
     * 工资明细编号
     *
     * 关联 {@link ErpPayrollItemDO#getId()}
     */
    private Long payrollItemId;
    /**
     * 工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 归属项目编号（可为真实工程项目或 OVERHEAD 公共费用项目）
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 来源类型：WORK_LOG 记工，MONTHLY_SALARY 固定月薪
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.PayrollAllocSourceKindEnum}
     */
    private String sourceKind;
    /**
     * 正常工时
     */
    private BigDecimal normalHours;
    /**
     * 加班工时
     */
    private BigDecimal overtimeHours;
    /**
     * 归属金额，单位：元
     */
    private BigDecimal workAmount;
    /**
     * 备注
     */
    private String remark;

}
