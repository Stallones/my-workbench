package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * ERP 其它出库单项 DO
 *
 * @author 芋道源码
 */
@TableName("erp_stock_out_item")
@KeySequence("erp_stock_out_item_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockOutItemDO extends BaseDO {

    /**
     * 出库项编号
     */
    @TableId
    private Long id;
    /**
     * 出库编号
     *
     * 关联 {@link ErpStockOutDO#getId()}
     */
    private Long outId;
    /**
     * 仓库编号
     *
     * 关联 {@link ErpWarehouseDO#getId()}
     */
    private Long warehouseId;
    /**
     * 产品编号
     *
     * 关联 旧产品编号
     */
    private Long productId;
    /**
     * 产品单位编号
     *
     * 冗余 旧产品单位编号
     */
    private Long productUnitId;
    /**
     * 产品单价
     */
    private BigDecimal productPrice;
    /**
     * 产品数量
     */
    private BigDecimal count;
    /**
     * 合计金额，单位：元
     */
    private BigDecimal totalPrice;
    /**
     * BOQ 材料项编号（旧口径兼容）
     */
    private Long boqItemId;
    /**
     * 计价清单项编号（甲供退回新口径）
     */
    private Long pricingItemId;
    private String ownerType;
    private String unit;
    private String itemCode;
    private String itemName;
    private String spec;
    private String material;
    private String category;
    /**
     * 指定批次明细；为空时按 FIFO
     */
    private Long batchItemId;
    /**
     * 备注
     */
    private String remark;

}