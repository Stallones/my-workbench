package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 工种 DO
 */
@TableName("erp_work_type")
@KeySequence("erp_work_type_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpWorkTypeDO extends BaseDO {

    /**
     * 工种编号
     */
    @TableId
    private Long id;
    /**
     * 工种编码
     */
    private String code;
    /**
     * 工种名称
     */
    private String name;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.WorkTypeStatusEnum}
     */
    private Integer status;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 默认日工价，单位：元/天
     *
     * 工人未配置个人默认日工价时回退到该值；0 表示未配置。
     */
    private BigDecimal defaultDailyWage;
    /**
     * 备注
     */
    private String remark;

}
