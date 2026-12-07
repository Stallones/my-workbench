package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 采购入库前批 B 料结存 Response VO")
@Data
public class ErpPreviousBStockRespVO {

    private Long catalogId;
    private Long boqItemId;
    private String itemCode;
    private String itemName;
    private String spec;
    private String unit;
    private BigDecimal remainCount;

}
