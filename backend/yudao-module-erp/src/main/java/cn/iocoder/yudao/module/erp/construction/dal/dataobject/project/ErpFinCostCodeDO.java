package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * erp 成本科目 DO
 *
 * 两级科目，parentId = 0 表示一级
 */
@TableName("erp_fin_cost_code")
@KeySequence("erp_fin_cost_code_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinCostCodeDO extends BaseDO {

    /**
     * 科目编号
     */
    @TableId
    private Long id;
    /**
     * 父科目编号
     *
     * 关联 {@link #getId()}，0 表示一级科目
     */
    private Long parentId;
    /**
     * 科目编码
     */
    private String code;
    /**
     * 科目名称
     */
    private String name;
    /**
     * 成本类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum}
     */
    private String costType;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.framework.common.enums.CommonStatusEnum}
     */
    private Integer status;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 备注
     */
    private String remark;

}
