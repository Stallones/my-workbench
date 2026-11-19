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
 * erp 质保金调整 DO
 *
 * adjustment_type: SETTLEMENT（竣工多退少补）/ MANUAL（手工）；
 * amount 有符号：正数补扣，负数退还；
 * status: 0 草稿 / 10 已审批 / 40 已作废（仅草稿可作废）。
 */
@TableName("erp_fin_retention_adjustment")
@KeySequence("erp_fin_retention_adjustment_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinRetentionAdjustmentDO extends BaseDO {

    /**
     * 调整单编号
     */
    @TableId
    private Long id;
    /**
     * 调整单号，格式 ZBTZ + yyyyMMdd + 6 位自增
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
     * 调整类型：SETTLEMENT/MANUAL
     */
    private String adjustmentType;
    /**
     * 调整日期
     */
    private LocalDate adjustmentDate;
    /**
     * 调整金额（有符号，正数补扣、负数退还）
     */
    private BigDecimal amount;
    /**
     * 调整原因
     */
    private String reason;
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
