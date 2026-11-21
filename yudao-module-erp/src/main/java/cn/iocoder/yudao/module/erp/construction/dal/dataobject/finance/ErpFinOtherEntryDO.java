package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 其他收入/支出 DO
 *
 * direction: IN 收入 / OUT 支出；status: 10 已生效 / 40 已作废。
 */
@TableName("erp_fin_other_entry")
@KeySequence("erp_fin_other_entry_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinOtherEntryDO extends BaseDO {

    /**
     * 其他收支编号
     */
    @TableId
    private Long id;
    /**
     * 单据号，格式 QT + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 资金账户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO#getId()}
     */
    private Long accountId;
    /**
     * 收支日期
     */
    private LocalDate entryDate;
    /**
     * 方向：IN 收入 / OUT 支出
     */
    private String direction;
    /**
     * 收支类别
     */
    private String category;
    /**
     * 金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 是否计入项目成本
     *
     * 仅支出（direction=OUT）且指定项目时生效，生效时写入 erp_project_cost。
     */
    private Boolean includeInCost;
    /**
     * 计入成本的类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum}，
     * 仅允许 LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER。
     */
    private String costType;
    /**
     * 关联业务类型
     *
     * PURCHASE_RETURN 采购退货现金退款；REWORK_CLAIM 返工赔款（阶段三预留）。
     */
    private String bizType;
    /**
     * 关联业务单据编号
     *
     * PURCHASE_RETURN 时为 erp_purchase_return.id
     */
    private Long bizId;
    /**
     * 对方名称
     */
    private String counterparty;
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
