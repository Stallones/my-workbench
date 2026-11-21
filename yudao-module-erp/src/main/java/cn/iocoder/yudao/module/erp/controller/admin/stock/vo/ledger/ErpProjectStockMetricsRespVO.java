package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目库存单行对账指标")
@Data
public class ErpProjectStockMetricsRespVO {

    @Schema(description = "累计入库（采购入库 + 甲供入库 净额）")
    private BigDecimal totalInCount = BigDecimal.ZERO;

    @Schema(description = "累计退货/退甲净额")
    private BigDecimal totalReturnCount = BigDecimal.ZERO;

    @Schema(description = "累计消耗（计量消耗/更正 + 辅材核销 净额）")
    private BigDecimal totalConsumeCount = BigDecimal.ZERO;

    @Schema(description = "当前结存估值（A 料为 0）")
    private BigDecimal valuationAmount = BigDecimal.ZERO;

}
