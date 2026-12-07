package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 机械月结关联付款记录 Response VO")
@Data
public class MachineSettlementPaymentRespVO {

    @Schema(description = "付款单编号", example = "1024")
    private Long paymentId;

    @Schema(description = "付款单号", example = "FK20261121000001")
    private String paymentNo;

    @Schema(description = "付款日期", example = "2026-11-21")
    private LocalDate paymentDate;

    @Schema(description = "本次付款金额", example = "500.000000")
    private BigDecimal amount;

    @Schema(description = "付款单状态", example = "20")
    private Integer status;

    @Schema(description = "付款单状态名称", example = "已过账")
    private String statusName;

    @Schema(description = "付款明细状态：0 待处理 / 10 成功 / 20 失败", example = "10")
    private Integer itemStatus;

    @Schema(description = "失败原因", example = "账户余额不足")
    private String failReason;

}
