package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 付款明细项目分摊 DO
 *
 * 用于跨项目工资/报销付款按源单明细净额占比固化项目现金流归属；
 * 采购入库/退货与单项目付款写 1 条 EXACT 分摊。
 * allocationBasis: EXACT 精确归属 / PROPORTIONAL 按源单明细净额占比固化
 */
@TableName("erp_fin_payment_item_project")
@KeySequence("erp_fin_payment_item_project_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinPaymentItemProjectDO extends BaseDO {

    /**
     * 分摊编号
     */
    @TableId
    private Long id;
    /**
     * 付款单编号
     *
     * 关联 {@link ErpFinPaymentDO#getId()}
     */
    private Long paymentId;
    /**
     * 付款明细编号
     *
     * 关联 {@link ErpFinPaymentItemDO#getId()}
     */
    private Long paymentItemId;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 分摊金额，单位：元；允许为负（采购退货）
     *
     * SUM(amount) == 对应付款明细的 amount
     */
    private BigDecimal amount;
    /**
     * 分摊依据
     *
     * EXACT：精确归属；PROPORTIONAL：按源单明细净额占比固化
     */
    private String allocationBasis;

    /**
     * 分摊依据 - 精确归属
     */
    public static final String BASIS_EXACT = "EXACT";
    /**
     * 分摊依据 - 按比例分摊
     */
    public static final String BASIS_PROPORTIONAL = "PROPORTIONAL";

}
