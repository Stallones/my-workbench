package cn.iocoder.yudao.module.erp.dal.dataobject.purchase;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ERP 采购清单 DO
 *
 * 公司级辅材历史库：(supplier_id, name, spec, unit) 唯一；
 * 累计数量/金额只由采购订单审批/反审批维护。
 */
@TableName("erp_purchase_catalog")
@KeySequence("erp_purchase_catalog_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpPurchaseCatalogDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 系统流水号，CGQD 前缀
     */
    private String code;
    /**
     * 物料分类，对应字典 erp_material_category
     */
    private String category;
    private String name;
    /**
     * 规格型号，空值归一化为 ""
     */
    private String spec;
    private String unit;
    /**
     * 供应商编号
     */
    private Long supplierId;
    /**
     * 参考未税单价
     */
    private BigDecimal refUnitPrice;
    /**
     * 默认发票类型
     */
    private String defaultInvoiceType;
    /**
     * 默认税率，百分比
     */
    private BigDecimal defaultTaxPercent;
    /**
     * 已审批采购订单累计数量
     */
    private BigDecimal cumulativeCount;
    /**
     * 已审批采购订单累计含税金额
     */
    private BigDecimal cumulativeAmount;
    /**
     * 最近审批采购日期
     */
    private LocalDate lastPurchaseDate;
    /**
     * 来源：MANUAL / ORDER_AUTO
     */
    private String sourceType;
    /**
     * 状态：0 启用 / 1 停用
     */
    private Integer status;
    private String remark;

}
