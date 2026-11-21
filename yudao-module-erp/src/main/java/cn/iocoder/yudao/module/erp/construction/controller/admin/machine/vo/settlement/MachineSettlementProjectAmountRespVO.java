package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 机械月结按项目汇总 Response VO")
@Data
public class MachineSettlementProjectAmountRespVO {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "项目净金额", example = "4500.000000")
    private BigDecimal amount;

}
