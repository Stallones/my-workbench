package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - erp 餐费月度每日状态 Response VO")
@Data
public class MealRecordMonthStatusRespVO {

    @Schema(description = "日期")
    private LocalDate mealDate;

    @Schema(description = "中餐状态（空表示未记）")
    private Integer lunchStatus;

    @Schema(description = "晚餐状态（空表示未记）")
    private Integer dinnerStatus;

    @Schema(description = "中餐份数")
    private Integer lunchCount;

    @Schema(description = "晚餐份数")
    private Integer dinnerCount;

    @Schema(description = "中餐总额")
    private BigDecimal lunchAmount;

    @Schema(description = "晚餐总额")
    private BigDecimal dinnerAmount;

}
