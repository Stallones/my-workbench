package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 工价版本 DO
 *
 * scopeType 见 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkRateScopeTypeEnum}；
 * workTypeId = 0 表示不限工种。
 */
@TableName("erp_work_rate")
@KeySequence("erp_work_rate_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpWorkRateDO extends BaseDO {

    /**
     * 工价编号
     */
    @TableId
    private Long id;
    /**
     * 范围类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkRateScopeTypeEnum}
     */
    private String scopeType;
    /**
     * 范围编号
     *
     * 根据 scopeType 关联工人、班组、工种或项目
     */
    private Long scopeId;
    /**
     * 工种编号，0 表示不限工种
     *
     * 关联 {@link ErpWorkTypeDO#getId()}
     */
    private Long workTypeId;
    /**
     * 单价，单位：元/小时
     */
    private BigDecimal unitPrice;
    /**
     * 加班倍率
     */
    private BigDecimal overtimeMultiplier;
    /**
     * 生效开始日期
     */
    private LocalDate effectiveFrom;
    /**
     * 生效结束日期，为空表示长期有效
     */
    private LocalDate effectiveTo;
    /**
     * 版本号
     */
    private Integer version;
    /**
     * 状态：0 正常，20 停用
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
