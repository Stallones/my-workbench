package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * erp 班组 DO
 */
@TableName("erp_team")
@KeySequence("erp_team_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpTeamDO extends BaseDO {

    /**
     * 班组编号
     */
    @TableId
    private Long id;
    /**
     * 班组编码
     */
    private String no;
    /**
     * 班组名称
     */
    private String name;
    /**
     * 项目编号
     *
     * 关联 {@link cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 工种编号
     *
     * 关联 {@link ErpWorkTypeDO#getId()}
     */
    private Long workTypeId;
    /**
     * 班组长工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long leaderWorkerId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.TeamStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
