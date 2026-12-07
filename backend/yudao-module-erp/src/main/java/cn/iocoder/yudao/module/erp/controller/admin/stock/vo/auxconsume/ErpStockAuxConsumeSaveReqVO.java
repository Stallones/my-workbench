package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 乙供辅材核销新增 Request VO")
@Data
public class ErpStockAuxConsumeSaveReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "现场仓编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "现场仓编号不能为空")
    private Long warehouseId;

    @Schema(description = "核销日期；缺省今天")
    private LocalDate bizDate;

    @Schema(description = "核销方式：MARK_EMPTY/PHYSICAL_ADJUST/RESTOCK_CLEAR",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "MARK_EMPTY")
    @NotNull(message = "核销方式不能为空")
    private String opType;

    @Schema(description = "补货顺手核销时的采购入库单编号", example = "4096")
    private Long sourcePurchaseInId;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "核销明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "核销明细不能为空")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "物料清单编号", example = "5001")
        private Long catalogId;

        @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
        private Long boqItemId;

        @Schema(description = "实盘余量；缺省 0", example = "0")
        private BigDecimal actualRemainCount;

        @Schema(description = "本次消耗数量（DIRECT_USE 模式使用）", example = "3")
        private BigDecimal consumeCount;

    }

}
