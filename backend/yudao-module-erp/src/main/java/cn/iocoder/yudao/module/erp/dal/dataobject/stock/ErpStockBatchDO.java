package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * ERP 库存批次 DO
 *
 * 一车 = 一批次 = 一张验收单；批次头只属于一个项目/仓库/货主。
 */
@TableName("erp_stock_batch")
@KeySequence("erp_stock_batch_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockBatchDO extends BaseDO {

    @TableId
    private Long id;
    /**
     * 全局批次号：yyyyMMdd-A01/B01
     */
    private String batchNo;
    private Long projectId;
    private Long warehouseId;
    /**
     * A 甲供 / B 乙自购
     */
    private String ownerType;
    /**
     * PURCHASE_IN / OWNER_SUPPLIED / OPENING
     */
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private LocalDate arrivalDate;
    private String truckNo;
    /**
     * 20 有效 / 40 作废
     */
    private Integer status;
    private BigDecimal totalAmountTaxIncl;
    /**
     * A_ZERO / B_TAX_INCL
     */
    private String costBasis;
    private String remark;

}
