package cn.iocoder.yudao.module.erp.construction.dal.dataobject.project;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * erp 项目与 ERP 单据关联 DO
 */
@TableName("erp_project_doc")
@KeySequence("erp_project_doc_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpProjectDocDO extends BaseDO {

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
     * ERP 单据类型
     */
    private String bizType;
    /**
     * ERP 单据编号
     */
    private Long bizId;
    /**
     * ERP 单据号
     */
    private String bizNo;
    /**
     * 备注
     */
    private String remark;

}
