package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日签证工人明细 Response VO")
@Data
public class EngChangeOrderWorkerRespVO {

    @Schema(description = "明细编号")
    private Long id;

    @Schema(description = "签证单编号")
    private Long changeOrderId;

    @Schema(description = "工人档案编号")
    private Long workerId;

    @Schema(description = "工人姓名")
    private String workerName;

    @Schema(description = "工种名称")
    private String workTypeName;

    @Schema(description = "工种档案编号")
    private Long workTypeId;

    @Schema(description = "工时（小时）")
    private BigDecimal workHours;

    @Schema(description = "工时单价")
    private BigDecimal hourlyRate;

    @Schema(description = "金额")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

}
