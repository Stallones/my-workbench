package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * 乙供辅材核销明细 DO
 *
 * book_count = actual_remain_count + consume_count。
 */
@TableName("erp_stock_aux_consume_item")
@KeySequence("erp_stock_aux_consume_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockAuxConsumeItemDO extends BaseDO {

    @TableId
    private Long id;
    private Long consumeId;
    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    private Long catalogId;
    private String itemCode;
    private String itemName;
    private String spec;
    private String unit;
    /**
     * 核销前账面结存
     */
    private BigDecimal bookCount;
    /**
     * 实盘后余量
     */
    private BigDecimal actualRemainCount;
    /**
     * 本次核销扣减数
     */
    private BigDecimal consumeCount;

}
