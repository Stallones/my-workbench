package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目库存汇总")
@Data
public class ErpStockSummaryRespVO {

    @Schema(description = "A 料在库品种数")
    private Long aMaterialCount = 0L;

    @Schema(description = "B 料在库品种数")
    private Long bMaterialCount = 0L;

    @Schema(description = "B 料期末结存估值（元）")
    private BigDecimal bValuationAmount = BigDecimal.ZERO;

    /** 显式命名：避免 Jackson 将 getAMaterialCount 序列化为 amaterialCount */
    @JsonProperty("aMaterialCount")
    public Long getAMaterialCount() {
        return aMaterialCount;
    }

    @JsonProperty("bMaterialCount")
    public Long getBMaterialCount() {
        return bMaterialCount;
    }

    @JsonProperty("bValuationAmount")
    public BigDecimal getBValuationAmount() {
        return bValuationAmount;
    }

}
