package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 机械月结明细 Response VO")
@Data
public class MachineSettlementItemRespVO {

    @Schema(description = "明细编号", example = "1024")
    private Long id;

    @Schema(description = "结算单编号", example = "2048")
    private Long settlementId;

    @Schema(description = "明细类型：SHIFT/ADJUST", example = "SHIFT")
    private String itemType;

    @Schema(description = "明细类型名称", example = "台班明细")
    private String itemTypeName;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "台班编号", example = "8192")
    private Long shiftId;

    @Schema(description = "台班单号", example = "TB20261121000001")
    private String shiftNo;

    @Schema(description = "机械编号", example = "16384")
    private Long machineId;

    @Schema(description = "机械编号", example = "JX20261121000001")
    private String machineNo;

    @Schema(description = "机械名称", example = "25T汽车吊")
    private String machineName;

    @Schema(description = "作业日期", example = "2026-11-21")
    private LocalDate workDate;

    @Schema(description = "台班天数", example = "1.000000")
    private BigDecimal shiftDays;

    @Schema(description = "日租单价", example = "1200.000000")
    private BigDecimal dailyRate;

    @Schema(description = "明细金额", example = "1200.000000")
    private BigDecimal amount;

    @Schema(description = "费用/调整说明", example = "进出场费")
    private String description;

    @Schema(description = "是否生效占用", example = "1")
    private Integer isActive;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
