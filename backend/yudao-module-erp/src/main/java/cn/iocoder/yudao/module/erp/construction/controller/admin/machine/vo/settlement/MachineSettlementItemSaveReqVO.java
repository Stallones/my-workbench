package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 机械月结明细新增/修改 Request VO")
@Data
public class MachineSettlementItemSaveReqVO {

    @Schema(description = "明细类型：SHIFT 台班 / ADJUST 调整", requiredMode = Schema.RequiredMode.REQUIRED, example = "SHIFT")
    @NotEmpty(message = "明细类型不能为空")
    private String itemType;

    @Schema(description = "成本归属项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "台班编号（SHIFT 必填）", example = "2048")
    private Long shiftId;

    @Schema(description = "机械编号（ADJUST 可选）", example = "4096")
    private Long machineId;

    @Schema(description = "金额（ADJUST 必填，正为加项、负为扣款；SHIFT 由后端按台班重算）", example = "500.00")
    private BigDecimal amount;

    @Schema(description = "费用/调整说明（ADJUST 必填）", example = "25T汽车吊进出场费")
    private String description;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
