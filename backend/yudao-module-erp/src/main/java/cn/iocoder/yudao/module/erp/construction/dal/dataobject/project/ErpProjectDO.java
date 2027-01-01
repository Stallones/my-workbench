package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * erp 项目 DO
 */
@TableName("erp_project")
@KeySequence("erp_project_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpProjectDO extends BaseDO {

    /**
     * 项目编号
     */
    @TableId
    private Long id;
    /**
     * 项目编码
     */
    private String no;
    /**
     * 项目名称
     */
    private String name;
    /**
     * 业主编号（历史字段，只读保留）
     *
     * 项目与合同已收敛为「甲方 = 项目主体」，新业务不再读写该字段；
     * 数据库列 erp_project.customer_id 保留不动。
     */
    private Long customerId;
    /**
     * 项目状态
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ProjectStatusEnum}
     */
    private Integer status;
    /**
     * 项目经理用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long managerUserId;
    /**
     * 项目地点
     */
    private String location;
    /**
     * 开工日期
     */
    private LocalDate startDate;
    /**
     * 竣工日期
     */
    private LocalDate endDate;
    /**
     * 合同金额，单位：元
     */
    private BigDecimal contractAmount;

    /**
     * 材料消耗来源：MEASUREMENT / PROGRESS / NONE，防同一项目双扣
     */
    private String consumptionSource;
    /**
     * 项目类型
     *
     * 枚举 {@link cn.iocoder.yudao.module.erp.construction.enums.ProjectTypeEnum}
     */
    private String projectType;
    /**
     * 是否默认项目
     */
    private Boolean defaultStatus;
    /**
     * 备注
     */
    private String remark;

}
