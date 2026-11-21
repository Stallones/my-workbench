package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 单机机械成本统计 Response VO")
@Data
public class MachineCostSummaryRespVO {

    @Schema(description = "机械编号；为空表示未指定机械的公共油修", example = "1024")
    private Long machineId;

    @Schema(description = "机械编号", example = "JX20261121000001")
    private String machineNo;

    @Schema(description = "机械名称", example = "25T汽车吊")
    private String machineName;

    @Schema(description = "权属类型：LEASED/OWNED", example = "LEASED")
    private String ownershipType;

    @Schema(description = "台班月结租金", example = "12000.000000")
    private BigDecimal settlementAmount;

    @Schema(description = "油料/维修报销金额", example = "3000.000000")
    private BigDecimal reimburseAmount;

    @Schema(description = "计入机械成本的其他支出金额（仅公共兜底行）", example = "0.000000")
    private BigDecimal otherEntryAmount;

    @Schema(description = "全口径合计 = 台班月结 + 油修报销 + 其他支出", example = "15000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "是否为未指定机械的公共成本兜底行", example = "false")
    private Boolean publicExpense;

}
