package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 未收应收精简 Response VO")
@Data
public class ReceivableSimpleRespVO {

    @Schema(description = "应收编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "应收单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "YS20261118000001")
    private String no;

    @Schema(description = "到期日", example = "2026-12-18")
    private LocalDate dueDate;

    @Schema(description = "应收金额", example = "40000.000000")
    private BigDecimal amount;

    @Schema(description = "已收金额", example = "10000.000000")
    private BigDecimal receivedAmount;

    @Schema(description = "未收金额", example = "30000.000000")
    private BigDecimal unreceivedAmount;

}
