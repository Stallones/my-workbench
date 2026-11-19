package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 记工单头 DO
 *
 * 同一项目 × 日期 × team_id IS NULL 唯一（deleted = 0）；team_id 仅保留历史数据，记工不再使用班组。
 */
@TableName("erp_work_log")
@KeySequence("erp_work_log_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpWorkLogDO extends BaseDO {

    /**
     * 记工单编号
     */
    @TableId
    private Long id;
    /**
     * 记工单号
     */
    private String no;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 班组编号（已退役，仅保留历史数据，记工不再使用）
     *
     * 关联 {@link ErpTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 记工日期
     */
    private LocalDate workDate;
    /**
     * 天气
     */
    private String weather;
    /**
     * 记工员用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long recorderUserId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum}
     */
    private Integer status;
    /**
     * 合计金额，单位：元
     */
    private BigDecimal totalAmount;
    /**
     * 确认人用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long confirmUserId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 备注
     */
    private String remark;

}
