package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - erp 餐费统计明细 Response VO")
@Data
public class MealRecordItemRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "餐费记录编号")
    private Long recordId;

    @Schema(description = "工人编号")
    private Long workerId;

    @Schema(description = "工号")
    private String workerNo;

    @Schema(description = "工人姓名")
    private String workerName;

    @Schema(description = "工种编号")
    private Long workTypeId;

    @Schema(description = "工种名称")
    private String workTypeName;

    @Schema(description = "餐份数")
    private Integer mealPortions;

    @Schema(description = "单价（元/份）")
    private BigDecimal unitPrice;

    @Schema(description = "行金额（元）")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

}
