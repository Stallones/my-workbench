package cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * erp 餐费统计用餐工人明细 DO
 */
@TableName("erp_meal_record_item")
@KeySequence("erp_meal_record_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpMealRecordItemDO extends BaseDO {

    /**
     * 明细编号
     */
    @TableId
    private Long id;
    /**
     * 餐费记录编号
     *
     * 关联 {@link ErpMealRecordDO#getId()}
     */
    private Long recordId;
    /**
     * 工人编号
     *
     * 关联 {@link ErpWorkerDO#getId()}
     */
    private Long workerId;
    /**
     * 工人姓名快照
     */
    private String workerName;
    /**
     * 工种编号快照
     */
    private Long workTypeId;
    /**
     * 餐份数（默认 1）
     */
    private Integer mealPortions;
    /**
     * 单价（元/份）
     */
    private BigDecimal unitPrice;
    /**
     * 行金额（元）
     */
    private BigDecimal amount;
    /**
     * 备注
     */
    private String remark;

}
