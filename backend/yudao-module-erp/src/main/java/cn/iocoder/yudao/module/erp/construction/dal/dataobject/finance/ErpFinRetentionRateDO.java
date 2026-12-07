package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 当月全局质保金比率 DO
 *
 * period_ym 唯一，格式 yyyy-MM；rate 存小数（0.03 = 3%）；
 * status: 0 启用 / 20 停用；停用视为无比率，提交计量时回退合同比例。
 */
@TableName("erp_fin_retention_rate")
@KeySequence("erp_fin_retention_rate_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinRetentionRateDO extends BaseDO {

    /**
     * 比率编号
     */
    @TableId
    private Long id;
    /**
     * 期间，格式 yyyy-MM
     */
    private String periodYm;
    /**
     * 质保金比率（小数，0.03 = 3%）
     */
    private BigDecimal rate;
    /**
     * 状态：0 启用 / 20 停用
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
