package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 统一口径计价清单 DO
 *
 * 整合合同内（CONTRACT_IN，源自 erp_boq_item 只读溯源）与合同外（CONTRACT_OUT）；
 * 区分统一口径（STANDARD：8 大管道/法兰/阀门/管件分类，含非金属全低压）与非标（CUSTOM：电气仪表/设备/其他）。
 */
@TableName("erp_pricing_item")
@KeySequence("erp_pricing_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpPricingItemDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 业主合同/补充协议编号；历史公共迁移项允许为 0
     */
    private Long contractId;
    /**
     * 范围标签：CONTRACT_IN 合同内 / CONTRACT_OUT 合同外
     */
    private String scopeType;
    /**
     * 口径模式：STANDARD 统一口径 / CUSTOM 非标
     */
    private String specMode;
    /**
     * 来源合同清单项编号（仅 CONTRACT_IN，只读溯源，不修改原表）
     */
    private Long boqItemId;
    /**
     * 历史定额迁移溯源编号（erp_eng_quota.id）
     */
    private Long legacyQuotaId;
    /**
     * 编号（如 DY-0001 / JJ20261122000001）
     */
    private String code;
    /**
     * 11 大精细分类
     */
    private String category;
    /**
     * 标准化名称（如 无缝钢管 / 平焊法兰(PL/SO) / 对焊法兰(WN) / 弯头三通 / 球阀 等）
     */
    private String name;
    /**
     * 材质大类（如 碳钢 / 不锈钢 / PP / PPR / UPVC）
     */
    private String material;
    /**
     * 材质牌号（如 20# / 304 / 316L / Q235B / PP / PPR / UPVC）
     */
    private String materialGrade;
    /**
     * 连接方式（如 电弧焊 / 氩电联焊 / 热风焊 / 热熔连接 / 法兰连接 / 螺纹连接）
     */
    private String connMethod;
    /**
     * 公称直径 DN（双径取大值，如 100mm）
     */
    private String dn;
    /**
     * 原规格说明/工作描述（如：夹套管-低压不锈钢氩电联焊直径65/100mm内）
     */
    private String description;
    /**
     * 计量单位
     */
    private String unit;
    /**
     * 数量（合同内锁定合同工程量；合同外为参考工程量）
     */
    private BigDecimal quantity;
    /**
     * 单价（合同内锁定合同单价）
     */
    private BigDecimal unitPrice;
    /**
     * 合价 = quantity × unitPrice
     */
    private BigDecimal amount;
    /**
     * 累计已审定计量数量
     */
    private BigDecimal measuredQuantity;
    /**
     * 累计已审定计量金额
     */
    private BigDecimal measuredAmount;
    /**
     * 扩展字段 1（设备类为单重(t)）
     */
    private String ext1;
    /**
     * 扩展字段 2（设备类为楼层）
     */
    private String ext2;
    /**
     * 排序号
     */
    private Integer sort;
    /**
     * 状态：0 启用 / 1 停用
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
