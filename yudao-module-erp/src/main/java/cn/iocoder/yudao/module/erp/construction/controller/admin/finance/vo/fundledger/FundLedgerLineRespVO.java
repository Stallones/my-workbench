package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 收支明细总账行 Response VO")
@Data
public class FundLedgerLineRespVO {

    @Schema(description = "行唯一键", requiredMode = Schema.RequiredMode.REQUIRED, example = "SALES_RECEIPT-1-1")
    private String lineKey;

    @Schema(description = "来源类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "SALES_RECEIPT")
    private String sourceType;

    @Schema(description = "来源名称", example = "销售收款")
    private String sourceName;

    @Schema(description = "来源单据编号", example = "1024")
    private Long sourceId;

    @Schema(description = "单据号", example = "SKD20261118000001")
    private String bizNo;

    @Schema(description = "业务日期", example = "2026-11-18")
    private LocalDate bizDate;

    @Schema(description = "业务发生时间")
    private LocalDateTime occurTime;

    @Schema(description = "账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long accountId;

    @Schema(description = "账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "方向：IN 收入 / OUT 支出", requiredMode = Schema.RequiredMode.REQUIRED, example = "IN")
    private String direction;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "5000.000000")
    private BigDecimal amount;

    @Schema(description = "该行账户在本次流水后的余额，单位：元", example = "15000.000000")
    private BigDecimal balance;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "项目分摊依据：EXACT 精确归属 / PROPORTIONAL 按比例分摊 / HISTORICAL_SPLIT 历史付款按明细拆算 / NET_OFFSET 负数分摊净额抵扣（方向已翻转）", example = "PROPORTIONAL")
    private String allocationBasis;

    @Schema(description = "是否为按比例估算的项目分摊金额", example = "true")
    private Boolean projectAllocationEstimated;

    @Schema(description = "其他收支是否计入项目成本（仅其他收支行）", example = "true")
    private Boolean includeInCost;

    @Schema(description = "计入成本的类型（仅其他收支行），如 MATERIAL", example = "MATERIAL")
    private String costType;

    @Schema(description = "关联业务类型（仅其他收支行），如 PURCHASE_RETURN", example = "PURCHASE_RETURN")
    private String bizType;

    @Schema(description = "对方名称", example = "某某建设集团")
    private String counterpartyName;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "是否内部流转（期初/转账不计入本期收支）", example = "false")
    private Boolean internal;

    @Schema(description = "行号（转账拆两行：1 转出、2 转入）", example = "1")
    private Integer lineNo;

}
