package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * erp 单据状态/操作事件 DO
 *
 * 追加式审计，不物理删除
 */
@TableName("erp_document_event")
@KeySequence("erp_document_event_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpDocumentEventDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 业务类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants}
     */
    private String bizType;
    /**
     * 业务编号
     */
    private Long bizId;
    /**
     * 操作动作
     */
    private String action;
    /**
     * 变更前状态
     */
    private Integer fromStatus;
    /**
     * 变更后状态
     */
    private Integer toStatus;
    /**
     * 操作人用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long operatorUserId;
    /**
     * 事件时间
     */
    private LocalDateTime eventTime;
    /**
     * 操作意见
     */
    private String comment;
    /**
     * 快照，JSON 字符串
     */
    private String snapshot;

}
