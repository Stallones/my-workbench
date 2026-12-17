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
 * erp 机械台班记录 DO
 *
 * 仅外租机械可录；台班确认后直接写项目成本并进入统一应付池，付款时回写已付金额。
 * 同机同日累计超过 1 天时必须填写 overtimeConfirmed 与 overtimeReason。
 */
@TableName("erp_machine_shift")
@KeySequence("erp_machine_shift_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMachineShiftDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 台班单号
     */
    private String no;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 机械编号
     */
    private Long machineId;
    /**
     * 出租供应商编号（创建时按机械档案快照）
     */
    private Long supplierId;
    /**
     * 租赁合同编号，可选
     */
    private Long contractId;
    /**
     * 作业日期
     */
    private LocalDate workDate;
    /**
     * 所属账期 YYYY-MM（由作业日期派生）
     */
    private String periodYm;
    /**
     * 本次台班天数
     */
    private BigDecimal shiftDays;
    /**
     * 本次执行日租单价
     */
    private BigDecimal dailyRate;
    /**
     * 台班金额 = round(shiftDays * dailyRate, 2)
     */
    private BigDecimal amount;
    /**
     * 已付金额（机械付款直接核销）
     */
    private BigDecimal paidAmount;
    /**
     * 同机同日累计超 1 天确认标志
     */
    private Boolean overtimeConfirmed;
    /**
     * 同机同日累计超 1 天原因
     */
    private String overtimeReason;
    /**
     * 机手/联系人
     */
    private String operatorName;
    /**
     * 作业内容/部位摘要
     */
    private String workContent;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum}
     */
    private Integer status;
    /**
     * 已占用台班的月结单编号
     */
    private Long settlementId;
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
