package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 库存对账 Response VO")
@Data
public class ErpStockReconciliationRespVO {

    @Schema(description = "聚合投影与批次余量差异")
    private List<Map<String, Object>> stockDiff;

    @Schema(description = "消耗行与 100 流水差异")
    private List<Map<String, Object>> consumptionDiff;

    @Schema(description = "流水幂等键重复")
    private List<Map<String, Object>> recordDuplicates;

    @Schema(description = "是否一致")
    private Boolean consistent;

}
