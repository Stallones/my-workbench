package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 甲方对账调整行新增 Request VO")
@Data
public class ReconciliationAdjustmentItemReqVO {

    @Schema(description = "对账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账编号不能为空")
    private Long reconciliationId;

    @Schema(description = "业务日期", example = "2026-11-30")
    private LocalDate bizDate;

    @Schema(description = "方向：1 增加应收，-1 减少应收", requiredMode = Schema.RequiredMode.REQUIRED, example = "-1")
    @NotNull(message = "方向不能为空")
    private Integer direction;

    @Schema(description = "我方金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    @NotNull(message = "我方金额不能为空")
    private BigDecimal ourAmount;

    @Schema(description = "甲方金额，缺省等于我方金额", example = "1000.000000")
    private BigDecimal theirAmount;

    @Schema(description = "说明", example = "上期期初差错调整")
    private String description;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
