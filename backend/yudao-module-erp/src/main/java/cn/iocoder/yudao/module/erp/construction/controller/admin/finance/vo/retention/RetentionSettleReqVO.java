package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 质保金竣工结算 Request VO")
@Data
public class RetentionSettleReqVO {

    @Schema(description = "质保金台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "质保金台账编号不能为空")
    private Long retentionId;

    @Schema(description = "最终结算金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200000.000000")
    @NotNull(message = "最终结算金额不能为空")
    private BigDecimal finalSettlementAmount;

    @Schema(description = "合同质保金比例（小数，为空时取合同 retention_rate）", example = "0.050000")
    private BigDecimal contractRetentionRate;

    @Schema(description = "结算说明", example = "竣工结算多退少补")
    private String reason;

}
