package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * erp 单据附件 DO
 *
 * fileId 指向 infra_file；fileUrl 为访问地址。
 */
@TableName("erp_fin_attachment")
@KeySequence("erp_fin_attachment_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpFinAttachmentDO extends BaseDO {

    /**
     * 附件编号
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
     * 文件编号
     *
     * 关联 infra_file 的 id 字段
     */
    private Long fileId;
    /**
     * 文件访问地址
     */
    private String fileUrl;
    /**
     * 文件名
     */
    private String fileName;
    /**
     * 文件大小，单位：字节
     */
    private Long fileSize;
    /**
     * 备注
     */
    private String remark;

}
