package cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 企业/清单外定额库 DO
 *
 * 同一 (code, spec) 在未删除数据中唯一；编码留空时由后端生成 DE 前缀流水。
 */
@TableName("erp_eng_quota")
@KeySequence("erp_eng_quota_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngQuotaDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 定额编码
     */
    private String code;
    /**
     * 定额项目名称
     */
    private String name;
    /**
     * 专业/类别
     */
    private String category;
    /**
     * 规格型号
     */
    private String spec;
    /**
     * 材质
     */
    private String material;
    /**
     * 计量单位
     */
    private String unit;
    /**
     * 定额参考单价
     */
    private BigDecimal unitPrice;
    /**
     * 定额来源说明
     */
    private String sourceDesc;
    /**
     * 状态
     *
     * 枚举 {@link cn.iocoder.yudao.framework.common.enums.CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
