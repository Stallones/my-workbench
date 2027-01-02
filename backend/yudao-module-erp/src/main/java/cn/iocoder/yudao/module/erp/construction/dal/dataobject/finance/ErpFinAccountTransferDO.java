package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.erp.construction.framework.mybatis.ErpEncryptTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 账户转账 DO
 *
 * status: 10 已生效 / 40 已作废；保存即生效，作废后不再进入总账。
 */
@TableName(value = "erp_fin_account_transfer", autoResultMap = true)
@KeySequence("erp_fin_account_transfer_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinAccountTransferDO extends BaseDO {

    /**
     * 转账编号
     */
    @TableId
    private Long id;
    /**
     * 转账单号，格式 ZZ + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 转出账户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO#getId()}
     */
    private Long fromAccountId;
    /**
     * 转入账户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO#getId()}
     */
    private Long toAccountId;
    /**
     * 转账日期
     */
    private LocalDate transferDate;
    /**
     * 转账金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 转账手续费，单位：元（默认 0，从转出账户另行扣减）
     */
    private BigDecimal feeAmount;
    /**
     * 转账用途（如：劳务费、备用金、内部调拨、补回私户垫付）
     */
    private String purpose;
    /**
     * 银行/客户方流水号
     */
    private String bankTxnNo;
    /**
     * 是否跨行：false 同行 / true 跨行
     */
    private Boolean crossBank;
    /**
     * 付款方银行信息快照
     */
    private String fromAccountHolderName;
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String fromBankAccountNo;
    private String fromBankName;
    private String fromBankBranchName;
    private String fromBankProvince;
    private String fromBankCity;
    private String fromBankUnionNo;
    /**
     * 收款方银行信息快照
     */
    private String toAccountHolderName;
    @TableField(typeHandler = ErpEncryptTypeHandler.class)
    private String toBankAccountNo;
    private String toBankName;
    private String toBankBranchName;
    private String toBankProvince;
    private String toBankCity;
    private String toBankUnionNo;
    /**
     * 状态
     *
     * 10 已生效 / 40 已作废
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
