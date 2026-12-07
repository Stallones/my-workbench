package cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 机械月结明细 DO
 *
 * SHIFT：台班明细，金额为正；ADJUST：调整项，正为加项、负为扣款。
 * 确认时按 item.id 逐条写 MACHINE 成本；整单作废时 isActive = 0。
 */
@TableName("erp_machine_settlement_item")
@KeySequence("erp_machine_settlement_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMachineSettlementItemDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 所属结算单编号
     */
    private Long settlementId;
    /**
     * 明细类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementItemTypeEnum}
     */
    private String itemType;
    /**
     * 成本归属项目编号
     */
    private Long projectId;
    /**
     * 台班编号（SHIFT 必填）
     */
    private Long shiftId;
    /**
     * 机械编号（SHIFT 必填，ADJUST 可选）
     */
    private Long machineId;
    /**
     * 作业日期快照
     */
    private LocalDate workDate;
    /**
     * 台班天数快照
     */
    private BigDecimal shiftDays;
    /**
     * 日租单价快照
     */
    private BigDecimal dailyRate;
    /**
     * 明细金额
     */
    private BigDecimal amount;
    /**
     * 费用/调整说明
     */
    private String description;
    /**
     * 占用锁标志：生效为 1，整单作废为 0
     */
    private Integer isActive;
    /**
     * 备注
     */
    private String remark;

}
