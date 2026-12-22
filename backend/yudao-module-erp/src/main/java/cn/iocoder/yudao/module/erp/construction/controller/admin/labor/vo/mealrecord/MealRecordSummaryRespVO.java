package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - erp 餐费统计汇总 Response VO")
@Data
public class MealRecordSummaryRespVO {

    @Schema(description = "记录数")
    private Long recordCount;

    @Schema(description = "总餐次数")
    private Long totalMealCount;

    @Schema(description = "中餐份数")
    private Long lunchCount;

    @Schema(description = "晚餐份数")
    private Long dinnerCount;

    @Schema(description = "餐费总额")
    private BigDecimal totalAmount;

    @Schema(description = "已付总额")
    private BigDecimal paidAmount;

    @Schema(description = "未付总额")
    private BigDecimal unpaidAmount;

    @Schema(description = "待入应付（草稿）总额")
    private BigDecimal draftAmount;

    @Schema(description = "已入应付总额")
    private BigDecimal confirmedAmount;

}
