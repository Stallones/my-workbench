package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDate;

/**
 * erp 班组成员 DO
 */
@TableName("erp_team_member")
@KeySequence("erp_team_member_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpTeamMemberDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 班组编号
     *
     * 关联 {@link ErpTeamDO#getId()}
     */
    private Long teamId;
    /**
     * 工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 加入日期
     */
    private LocalDate joinDate;
    /**
     * 离开日期
     */
    private LocalDate leaveDate;
    /**
     * 是否班组长
     */
    private Boolean isLeader;
    /**
     * 备注
     */
    private String remark;

}
