package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 项目成本台账 DO
 *
 * 追加式台账（V33 版本化）：
 * - 原业务分录：{@link #reversalOf} 为空，direction = 1（正常成本）或 -1（退货/冲减等负向原分录）；
 * - 反向分录：{@link #reversalOf} 指向原分录，direction 与原分录相反。
 */
@TableName("erp_project_cost")
@KeySequence("erp_project_cost_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpProjectCostDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 项目编号
     *
     * 关联 {@link ErpProjectDO#getId()}
     */
    private Long projectId;
    /**
     * 成本类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum}
     */
    private String costType;
    /**
     * 成本科目编号
     *
     * 关联 {@link ErpFinCostCodeDO#getId()}，0 表示未指定
     */
    private Long costCodeId;
    /**
     * 来源类型，例如 PAYROLL、REIMBURSE
     */
    private String sourceType;
    /**
     * 来源单据编号
     */
    private Long sourceId;
    /**
     * 来源单据明细编号
     */
    private Long sourceItemId;
    /**
     * 金额，单位：元
     */
    private BigDecimal amount;
    /**
     * 业务日期
     */
    private LocalDate businessDate;
    /**
     * 方向：1 正向（正常成本，或负向原分录的反冲），-1 反向（冲销分录，或退货等负向原分录）
     */
    private Integer direction;
    /**
     * 被冲销的成本编号
     *
     * 关联 {@link #getId()}
     */
    private Long reversalOf;
    /**
     * 来源单据过账版本
     *
     * 反审核后重审递增（采购入库/退货）；付款失败重发恒为 0
     */
    private Integer postingVersion;
    /**
     * 备注
     */
    private String remark;

}
