package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 甲方对账明细 Response VO")
@Data
public class ReconciliationItemRespVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long reconciliationId;

    @Schema(description = "业务类型：CONTRACT/MEASUREMENT/RECEIVABLE/INVOICE/RECEIPT/ADJUSTMENT",
            example = "MEASUREMENT")
    private String bizType;

    @Schema(description = "业务单据编号", example = "8192")
    private Long bizId;

    @Schema(description = "业务单据号", example = "JL20261118000001")
    private String bizNo;

    @Schema(description = "业务日期", example = "2026-11-15")
    private LocalDate bizDate;

    @Schema(description = "方向：1 增加应收，-1 减少应收，0 仅备注", example = "1")
    private Integer direction;

    @Schema(description = "我方金额", example = "40000.000000")
    private BigDecimal ourAmount;

    @Schema(description = "甲方金额", example = "39000.000000")
    private BigDecimal theirAmount;

    @Schema(description = "差异 = 我方 - 甲方", example = "1000.000000")
    private BigDecimal differenceAmount;

    @Schema(description = "说明", example = "本期计量")
    private String description;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
