package cn.iocoder.yudao.module.erp.service.stock.bo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 库存反冲命令：按原来源单据 + 原过账版本，逐条原批次流水精确回补。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockReverseCmd {

    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    /**
     * 原流水业务类型，如 70/80/90/100/110
     */
    private Integer originalBizType;
    /**
     * 反冲流水业务类型，如 71/81/91/101/111
     */
    private Integer reverseBizType;
    private Integer postingVersion;
    private LocalDateTime bizTime;

}
