package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 其他收入/支出 Response VO")
@Data
public class FundOtherEntryRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "单据号", requiredMode = Schema.RequiredMode.REQUIRED, example = "QT20261119000001")
    private String no;

    @Schema(description = "资金账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long accountId;

    @Schema(description = "资金账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "收支日期", example = "2026-11-19")
    private LocalDate entryDate;

    @Schema(description = "方向：IN 收入 / OUT 支出", example = "IN")
    private String direction;

    @Schema(description = "收支类别", example = "利息收入")
    private String category;

    @Schema(description = "金额，单位：元", example = "100.000000")
    private BigDecimal amount;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "是否计入项目成本", example = "false")
    private Boolean includeInCost;

    @Schema(description = "计入成本的类型", example = "EXPENSE")
    private String costType;

    @Schema(description = "关联业务类型：PURCHASE_RETURN / REWORK_CLAIM", example = "PURCHASE_RETURN")
    private String bizType;

    @Schema(description = "关联业务单据编号", example = "8192")
    private Long bizId;

    @Schema(description = "对方名称", example = "某某单位")
    private String counterparty;

    @Schema(description = "状态：10 已生效 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
