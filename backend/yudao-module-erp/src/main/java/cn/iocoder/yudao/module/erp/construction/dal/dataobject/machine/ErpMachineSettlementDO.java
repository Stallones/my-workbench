package cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 机械月度结算单 DO
 *
 * 唯一成本过账点：确认时按结算明细逐条写 MACHINE 成本并形成统一应付。
 * 同供应商同月允许多张结算单；projectId 仅在全部明细同属一个项目时填入。
 */
@TableName("erp_machine_settlement")
@KeySequence("erp_machine_settlement_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMachineSettlementDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 结算单号
     */
    private String no;
    /**
     * 收款供应商编号
     */
    private Long supplierId;
    /**
     * 单项目快捷字段；跨项目明细时为空
     */
    private Long projectId;
    /**
     * 租赁合同编号，可选
     */
    private Long contractId;
    /**
     * 结算月份 YYYY-MM
     */
    private String periodYm;
    /**
     * 结算/入账日期
     */
    private LocalDate settleDate;
    /**
     * 台班汇总金额
     */
    private BigDecimal shiftAmount;
    /**
     * 调整/扣减汇总金额
     */
    private BigDecimal adjustAmount;
    /**
     * 应付金额 = shiftAmount + adjustAmount
     */
    private BigDecimal payableAmount;
    /**
     * 累计已付金额
     */
    private BigDecimal paidAmount;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum}
     */
    private Integer status;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 确认人用户编号
     */
    private Long confirmUserId;
    /**
     * 确认人
     */
    private String confirmedBy;
    /**
     * 备注
     */
    private String remark;

}
