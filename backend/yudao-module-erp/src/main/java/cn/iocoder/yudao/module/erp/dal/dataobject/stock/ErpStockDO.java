package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * ERP 产品库存 DO
 *
 * @author 芋道源码
 */
@TableName("erp_stock")
@KeySequence("erp_stock_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 产品编号
     *
     * 关联 旧产品编号
     */
    private Long productId;
    /**
     * BOQ 材料项编号；旧口径兼容
     */
    private Long boqItemId;
    /**
     * 物料来源：PRICING 计价清单 / CATALOG 物料清单 / BOQ_LEGACY
     */
    private String itemSource;
    /**
     * 来源主键（erp_pricing_item.id 或 erp_purchase_catalog.id）
     */
    private Long itemId;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 货主类型：A 甲供 / B 乙自购
     */
    private String ownerType;
    /**
     * 仓库编号
     *
     * 关联 {@link ErpWarehouseDO#getId()}
     */
    private Long warehouseId;
    /**
     * 库存数量
     */
    private BigDecimal count;

}