package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 报销明细 DO
 *
 * expenseCategory=WORKER_TRAVEL 时带 workerId/teamId（工人往返/调遣车船费）。
 * 审批金额按明细金额占比分摊，尾差落最后一条。
 */
@TableName("erp_fin_reimburse_item")
@KeySequence("erp_fin_reimburse_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinReimburseItemDO extends BaseDO {

    /**
     * 报销明细编号
     */
    @TableId
    private Long id;
    /**
     * 报销单编号
     *
     * 关联 {@link ErpFinReimburseDO#getId()}
     */
    private Long reimburseId;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 成本科目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO#getId()}，0 表示未指定
     */
    private Long costCodeId;
    /**
     * 费用类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum}
     */
    private String expenseCategory;
    /**
     * 金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 税额，单位：元
     */
    private BigDecimal taxAmount;
    /**
     * 发票号
     */
    private String invoiceNo;
    /**
     * 工人编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 班组编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 关联机械编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO#getId()}；
     * 油料/维修报销可选，null 表示公共/未指定机械。
     */
    private Long machineId;
    /**
     * 是否允许机械租金含油/含修冲突覆盖
     *
     * true 表示报销人已显式确认该笔油料/维修费用虽命中机械租金含油/含修，
     * 仍需要单独报销；审批时重新校验并使用 remark 作为覆盖原因。
     */
    private Boolean allowIncludedOverride;
    /**
     * 费用说明
     */
    private String description;
    /**
     * 备注
     */
    private String remark;

}
