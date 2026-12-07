package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * erp 质保金释放单 DO
 *
 * release_type: PARTIAL/FULL；status: 0 草稿 / 10 已审批 / 40 已作废；
 * 审批后生成 source_type=RETAINAGE 的应收并回写台账。
 */
@TableName("erp_fin_retention_release")
@KeySequence("erp_fin_retention_release_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinRetentionReleaseDO extends BaseDO {

    /**
     * 释放单编号
     */
    @TableId
    private Long id;
    /**
     * 释放单号，格式 ZBS + yyyyMMdd + 6 位自增
     */
    private String no;
    /**
     * 质保金台账编号
     *
     * 关联 {@link ErpFinRetentionDO#getId()}
     */
    private Long retentionId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 合同编号
     */
    private Long contractId;
    /**
     * 释放日期
     */
    private LocalDate releaseDate;
    /**
     * 释放类型：PARTIAL/FULL
     */
    private String releaseType;
    /**
     * 释放金额
     */
    private BigDecimal amount;
    /**
     * 生成的应收编号
     */
    private Long receivableId;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.RetentionDocStatusEnum}
     */
    private Integer status;
    /**
     * 审批时间
     */
    private LocalDateTime approveTime;
    /**
     * 审批人
     */
    private Long approvedBy;
    /**
     * 备注
     */
    private String remark;

}
