package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 按合同质保金台账 DO
 *
 * retention_type: QUALITY/PERFORMANCE/WAGE_DEPOSIT/OTHER；
 * status: 0 计提中 / 10 已结算 / 20 已释放完毕；
 * balance_amount = retained_amount + adjusted_amount - released_amount，不得为负。
 */
@TableName("erp_fin_retention")
@KeySequence("erp_fin_retention_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinRetentionDO extends BaseDO {

    /**
     * 台账编号
     */
    @TableId
    private Long id;
    /**
     * 台账号，格式 ZBJ + yyyyMMdd + 6 位自增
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
     * 质保金类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.RetentionTypeEnum}
     */
    private String retentionType;
    /**
     * 最终结算金额
     */
    private BigDecimal finalSettlementAmount;
    /**
     * 合同质保金比例快照（小数）
     */
    private BigDecimal contractRetentionRate;
    /**
     * 目标金额 = final_settlement_amount × contract_retention_rate
     */
    private BigDecimal targetAmount;
    /**
     * 累计已扣
     */
    private BigDecimal retainedAmount;
    /**
     * 累计调整（有符号）
     */
    private BigDecimal adjustedAmount;
    /**
     * 累计已释放
     */
    private BigDecimal releasedAmount;
    /**
     * 余额
     */
    private BigDecimal balanceAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum}
     */
    private Integer status;
    /**
     * 结算日期
     */
    private LocalDate settledDate;
    /**
     * 备注
     */
    private String remark;

}
