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
 * erp 甲方收款 DO
 *
 * receipt_type: ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER；
 * settlement_type: CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER；
 * status: 0 草稿 / 10 已过账 / 40 已作废；
 * unallocated_amount = amount - allocated_amount。
 */
@TableName("erp_fin_owner_receipt")
@KeySequence("erp_fin_owner_receipt_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinOwnerReceiptDO extends BaseDO {

    /**
     * 收款编号
     */
    @TableId
    private Long id;
    /**
     * 收款单号，格式 SK + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号（预收可为空）
     */
    private Long contractId;
    /**
     * 客户编号
     */
    private Long customerId;
    /**
     * 收款类型
     */
    private String receiptType;
    /**
     * 结算方式
     */
    private String settlementType;
    /**
     * 结算账户编号（仅 CASH 必填）
     */
    private Long accountId;
    /**
     * 收款日期
     */
    private LocalDate receiptDate;
    /**
     * 收款金额（冲抵应收毛额）
     */
    private BigDecimal amount;
    /**
     * 资质公司扣税/税差（过账写入项目成本 TAX）
     */
    private BigDecimal qualTaxDeductAmount;
    /**
     * 资质公司扣管理费/挂靠费（过账写入项目成本 EXPENSE）
     */
    private BigDecimal qualMgmtFeeAmount;
    /**
     * 实际银行收款净额（资金总账与毛利实收口径）
     */
    private BigDecimal netCashAmount;
    /**
     * 已分配金额
     */
    private BigDecimal allocatedAmount;
    /**
     * 未分配金额
     */
    private BigDecimal unallocatedAmount;
    /**
     * 银行流水号
     */
    private String bankTxnNo;
    /**
     * 状态
     */
    private Integer status;
    /**
     * 出纳退回原因
     */
    private String returnReason;
    /**
     * 过账时间
     */
    private LocalDateTime postedTime;
    /**
     * 备注
     */
    private String remark;

}
