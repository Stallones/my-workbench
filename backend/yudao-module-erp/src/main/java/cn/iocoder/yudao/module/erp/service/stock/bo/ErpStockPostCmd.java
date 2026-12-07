package cn.iocoder.yudao.module.erp.service.stock.bo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存过账命令
 *
 * direction=IN 时创建批次并增加库存；direction=OUT 时按批次 FIFO（或指定 batchItemId）扣减。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockPostCmd {

    /**
     * IN / OUT
     */
    private String direction;
    /**
     * 来源类型，见 ErpStockSourceTypeEnum
     */
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    /**
     * 来源单据过账版本
     */
    private Integer postingVersion;
    private Integer bizType;
    private LocalDateTime bizTime;

    private Long projectId;
    private Long contractId;
    private Long warehouseId;
    /**
     * A 甲供 / B 乙自购
     */
    private String ownerType;

    /**
     * 入库批次号；为空时自动生成
     */
    private String batchNo;
    private LocalDate arrivalDate;
    private String truckNo;
    private String costBasis;
    private String batchRemark;

    private List<ErpStockPostItem> items;

}
