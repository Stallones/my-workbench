package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDate;

/**
 * 乙供辅材核销单 DO
 *
 * 只扣减 B 货主数量账与批次，不写 erp_project_cost。
 */
@TableName("erp_stock_aux_consume")
@KeySequence("erp_stock_aux_consume_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockAuxConsumeDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 核销单号：FLHX + yyyyMMdd + 6 位自增
     */
    private String no;
    private Long projectId;
    private Long warehouseId;
    private LocalDate bizDate;
    /**
     * 枚举 {@link cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum}
     */
    private String opType;
    /**
     * 补货顺手核销时的采购入库单编号
     */
    private Long sourcePurchaseInId;
    /**
     * 20 已生效 / 40 已作废
     */
    private Integer status;
    private Integer postingVersion;
    private String remark;

}
