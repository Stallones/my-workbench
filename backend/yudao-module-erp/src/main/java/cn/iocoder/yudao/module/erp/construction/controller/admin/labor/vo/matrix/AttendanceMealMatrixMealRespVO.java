package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵餐费 Response VO")
@Data
public class AttendanceMealMatrixMealRespVO {

    @Schema(description = "餐费记录状态")
    private Integer status;

    @Schema(description = "餐份数")
    private Integer mealPortions;

    @Schema(description = "登记单价")
    private BigDecimal unitPrice;

    @Schema(description = "登记金额")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "餐费记录编号")
    private Long recordId;

    @Schema(description = "餐费明细编号")
    private Long itemId;

}
