package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 机械台班新增/修改 Request VO")
@Data
public class MachineShiftSaveReqVO {

    @Schema(description = "台班编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "机械编号（必须是启用外租机械）", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "机械编号不能为空")
    private Long machineId;

    @Schema(description = "租赁合同编号（可选）", example = "4096")
    private Long contractId;

    @Schema(description = "作业日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-21")
    @NotNull(message = "作业日期不能为空")
    private LocalDate workDate;

    @Schema(description = "台班天数，支持 0.5 等小数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.0")
    @NotNull(message = "台班天数不能为空")
    @DecimalMin(value = "0.000001", message = "台班天数必须大于 0")
    private BigDecimal shiftDays;

    @Schema(description = "本次执行日租单价", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200.00")
    @NotNull(message = "日租单价不能为空")
    @DecimalMin(value = "0", message = "日租单价不能为负")
    private BigDecimal dailyRate;

    @Schema(description = "同机同日累计超 1 天确认标志", example = "false")
    private Boolean overtimeConfirmed;

    @Schema(description = "同机同日累计超 1 天原因", example = "夜间加班")
    private String overtimeReason;

    @Schema(description = "机手/联系人", example = "张师傅")
    private String operatorName;

    @Schema(description = "作业内容/部位摘要", example = "3 号厂房吊装")
    private String workContent;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
