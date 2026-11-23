package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 乙供辅材核销 Response VO")
@Data
public class ErpStockAuxConsumeRespVO {

    private Long id;
    private String no;
    private Long projectId;
    private String projectName;
    private Long warehouseId;
    private String warehouseName;
    private LocalDate bizDate;
    private String opType;
    private Long sourcePurchaseInId;
    private Integer status;
    private Integer postingVersion;
    private String remark;
    private LocalDateTime createTime;
    private List<Item> items;

    @Data
    public static class Item {

        private Long id;
        private String itemSource;
        private Long itemId;
        private Long catalogId;
        private Long boqItemId;
        private String itemCode;
        private String itemName;
        private String spec;
        private String unit;
        private BigDecimal bookCount;
        private BigDecimal actualRemainCount;
        private BigDecimal consumeCount;

    }

}
