package cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * 工程量消耗 DO
 *
 * sourceType=MEASUREMENT 时 sourceId=计量单 id、sourceItemId=计量行 id；
 * 未来进度 sourceType=PROGRESS。quantity 是实际用量绝对数。
 */
@TableName("erp_engineering_consumption")
@KeySequence("erp_engineering_consumption_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpEngineeringConsumptionDO extends BaseDO {

    @TableId
    private Long id;
    private String sourceType;
    private Long sourceId;
    private Long sourceItemId;
    private Long projectId;
    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    private String itemCode;
    private String itemName;
    private String ownerType;
    private Long warehouseId;
    private BigDecimal quantity;
    private String unit;
    /**
     * 0 草稿 / 20 已过账 / 40 已反冲
     */
    private Integer status;
    private Integer postingVersion;
    private String remark;

}
