package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲方对账 Response VO")
@Data
public class ReconciliationRespVO {

    @Schema(description = "对账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对账号", requiredMode = Schema.RequiredMode.REQUIRED, example = "DZ20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "客户名称", example = "某某建设集团")
    private String customerName;

    @Schema(description = "期间开始（含）", example = "2026-11-01")
    private LocalDate periodStart;

    @Schema(description = "期间结束（含）", example = "2026-11-30")
    private LocalDate periodEnd;

    @Schema(description = "期初余额", example = "10000.000000")
    private BigDecimal openingBalance;

    @Schema(description = "本期我方金额", example = "9000.000000")
    private BigDecimal ourAmount;

    @Schema(description = "本期甲方金额", example = "8000.000000")
    private BigDecimal theirAmount;

    @Schema(description = "本期差异", example = "1000.000000")
    private BigDecimal differenceAmount;

    @Schema(description = "期末余额", example = "19000.000000")
    private BigDecimal closingBalance;

    @Schema(description = "状态：0 草稿，10 已确认，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认人", example = "1")
    private Long confirmedBy;

    @Schema(description = "备注（含差异说明）", example = "差异说明")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "对账明细")
    private List<ReconciliationItemRespVO> items;

}
