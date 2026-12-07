package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目库存 Response VO")
@Data
public class ErpProjectStockRespVO {

    @Schema(description = "库存编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "BOQ 材料项编号（旧口径兼容）", example = "4096")
    private Long boqItemId;

    @Schema(description = "库存物料来源：PRICING 计价清单 / CATALOG 物料清单 / BOQ_LEGACY")
    private String itemSource;

    @Schema(description = "来源主键（计价清单/物料清单编号）")
    private Long itemId;

    @Schema(description = "材料编码")
    private String itemCode;

    @Schema(description = "材料名称")
    private String itemName;

    @Schema(description = "规格型号")
    private String spec;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "分类（计价分类或采购分类）")
    private String category;

    @Schema(description = "计价范围标签（CONTRACT_IN/CONTRACT_OUT，仅 PRICING）")
    private String scopeType;

    @Schema(description = "供应商名称（仅 CATALOG）")
    private String supplierName;

    @Schema(description = "物料来源（兼容显示）")
    private String materialSource;

    @Schema(description = "合同清单量（仅 CONTRACT 来源）")
    private BigDecimal contractQuantity;

    @Schema(description = "累计入库")
    private BigDecimal totalInCount;

    @Schema(description = "累计退货/退甲")
    private BigDecimal totalReturnCount;

    @Schema(description = "累计消耗")
    private BigDecimal totalConsumeCount;

    @Schema(description = "当前结存估值")
    private BigDecimal valuationAmount;

    @Schema(description = "现场仓编号", example = "2048")
    private Long warehouseId;

    @Schema(description = "现场仓名称")
    private String warehouseName;

    @Schema(description = "货主类型：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "库存数量", example = "100.000000")
    private BigDecimal count;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
