package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 记工明细 DO
 *
 * 日工价制：hourly = dailyWage / 9；正常工资 = dailyWage * normalHours / 9；
 * 加班费 = dailyWage * overtimeHours * overtimeMultiplier / 9；amount = 正常工资 + 加班费。
 * rateId 仅保留历史数据，记工不再解析工价版本；payrollId 在生成工资单时回填，防止同一工时重复进工资。
 */
@TableName("erp_work_log_item")
@KeySequence("erp_work_log_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpWorkLogItemDO extends BaseDO {

    /**
     * 明细编号
     */
    @TableId
    private Long id;
    /**
     * 记工单编号
     *
     * 关联 {@link ErpWorkLogDO#getId()}
     */
    private Long logId;
    /**
     * 工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 班组编号（已退役，仅保留历史数据，记工不再使用）
     *
     * 关联 {@link ErpTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 工种编号
     *
     * 关联 {@link ErpWorkTypeDO#getId()}
     */
    private Long workTypeId;
    /**
     * 记工日期
     */
    private LocalDate workDate;
    /**
     * 出勤类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum}
     */
    private String attendanceType;
    /**
     * 正常工时
     */
    private BigDecimal normalHours;
    /**
     * 加班工时
     */
    private BigDecimal overtimeHours;
    /**
     * 工价编号（已退役，仅保留历史数据；新记工不再写入）
     *
     * 关联 {@link ErpWorkRateDO#getId()}
     */
    private Long rateId;
    /**
     * 日工价，单位：元/天
     */
    private BigDecimal dailyWage;
    /**
     * 工价单价（小时单价 = 日工价 / 9），单位：元/小时
     */
    private BigDecimal unitPrice;
    /**
     * 加班倍率
     */
    private BigDecimal overtimeMultiplier;
    /**
     * 加班费，单位：元
     */
    private BigDecimal overtimePay;
    /**
     * 金额（正常工资 + 加班费），单位：元
     */
    private BigDecimal amount;
    /**
     * 工资单编号；为空表示尚未进入工资单
     *
     * 关联 {@link ErpPayrollDO#getId()}
     */
    private Long payrollId;
    /**
     * 备注
     */
    private String remark;

}
