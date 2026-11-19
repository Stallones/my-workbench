package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 甲方对账明细更新 Request VO")
@Data
public class ReconciliationItemUpdateReqVO {

    @Schema(description = "对账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账编号不能为空")
    private Long reconciliationId;

    @Schema(description = "待更新明细（甲方金额、说明）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "对账明细不能为空")
    @Valid
    private List<Item> items;

    @Schema(description = "对账明细更新项")
    @Data
    public static class Item {

        @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
        @NotNull(message = "明细编号不能为空")
        private Long id;

        @Schema(description = "甲方金额", example = "39000.000000")
        private BigDecimal theirAmount;

        @Schema(description = "说明", example = "本期计量（甲方确认值）")
        private String description;

    }

}
