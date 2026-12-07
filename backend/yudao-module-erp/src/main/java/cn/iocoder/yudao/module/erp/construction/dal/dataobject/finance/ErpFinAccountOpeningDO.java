package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp ERP 账户期初余额 DO
 *
 * 资金台账只读汇总：期初 + ERP 已审核收付 + erp 已过账收付。
 */
@TableName("erp_fin_account_opening")
@KeySequence("erp_fin_account_opening_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinAccountOpeningDO extends BaseDO {

    /**
     * 期初编号
     */
    @TableId
    private Long id;
    /**
     * ERP 结算账户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO#getId()}
     */
    private Long accountId;
    /**
     * 期初日期
     */
    private LocalDate openingDate;
    /**
     * 期初余额，单位：元
     */
    private BigDecimal openingBalance;
    /**
     * 备注
     */
    private String remark;

}
