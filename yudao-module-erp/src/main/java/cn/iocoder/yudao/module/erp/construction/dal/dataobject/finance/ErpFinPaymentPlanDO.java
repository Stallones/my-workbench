package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 合同收付款计划 DO
 *
 * plan_stage: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER；
 * status: 0 未执行 / 10 已生成应收 / 40 已作废。
 */
@TableName("erp_fin_payment_plan")
@KeySequence("erp_fin_payment_plan_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinPaymentPlanDO extends BaseDO {

    /**
     * 计划编号
     */
    @TableId
    private Long id;
    /**
     * 计划单号，格式 FKJH + yyyyMMdd + 6 位自增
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
     * 计划阶段：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER
     */
    private String planStage;
    /**
     * 计划名称
     */
    private String planName;
    /**
     * 到期日
     */
    private LocalDate dueDate;
    /**
     * 计划金额
     */
    private BigDecimal amount;
    /**
     * 付款比例（小数）
     */
    private BigDecimal percent;
    /**
     * 付款条件
     */
    private String paymentCondition;
    /**
     * 状态：0 未执行 / 10 已生成应收 / 40 已作废
     */
    private Integer status;
    /**
     * 生成的应收编号
     */
    private Long receivableId;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 备注
     */
    private String remark;

}
