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
 * erp 甲方对账单头 DO
 *
 * status: 0 草稿 / 10 已确认 / 40 已作废；确认后锁定；
 * closing_balance = opening_balance + Σ(direction × our_amount)。
 */
@TableName("erp_fin_reconciliation")
@KeySequence("erp_fin_reconciliation_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReconciliationDO extends BaseDO {

    /**
     * 对账编号
     */
    @TableId
    private Long id;
    /**
     * 对账单号，格式 DZ + yyyyMMdd + 6 位自增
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
     * 期间开始（含）
     */
    private LocalDate periodStart;
    /**
     * 期间结束（含）
     */
    private LocalDate periodEnd;
    /**
     * 期初余额
     */
    private BigDecimal openingBalance;
    /**
     * 本期我方金额
     */
    private BigDecimal ourAmount;
    /**
     * 本期甲方金额
     */
    private BigDecimal theirAmount;
    /**
     * 本期差异
     */
    private BigDecimal differenceAmount;
    /**
     * 期末余额
     */
    private BigDecimal closingBalance;
    /**
     * 状态：0 草稿 / 10 已确认 / 40 已作废
     */
    private Integer status;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 确认人
     */
    private Long confirmedBy;
    /**
     * 备注
     */
    private String remark;

}
