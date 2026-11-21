package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 其他收入/支出新增 Request VO")
@Data
public class FundOtherEntrySaveReqVO {

    @Schema(description = "方向：IN 收入 / OUT 支出", requiredMode = Schema.RequiredMode.REQUIRED, example = "IN")
    @NotEmpty(message = "收支方向不能为空")
    private String direction;

    @Schema(description = "资金账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "账户编号不能为空")
    private Long accountId;

    @Schema(description = "收支日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-19")
    @NotNull(message = "收支日期不能为空")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate entryDate;

    @Schema(description = "收支类别", example = "利息收入")
    private String category;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.000000")
    @NotNull(message = "金额不能为空")
    private BigDecimal amount;

    @Schema(description = "项目编号（可为空；计入成本时必填）", example = "4096")
    private Long projectId;

    @Schema(description = "是否计入项目成本（仅支出有效）", example = "false")
    private Boolean includeInCost;

    @Schema(description = "计入成本的类型：LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER", example = "EXPENSE")
    private String costType;

    @Schema(description = "关联业务类型：PURCHASE_RETURN 采购退货现金退款 / REWORK_CLAIM 返工赔款", example = "PURCHASE_RETURN")
    private String bizType;

    @Schema(description = "关联业务单据编号（退货现金退款时为采购退货单编号）", example = "8192")
    private Long bizId;

    @Schema(description = "对方名称", example = "某某单位")
    private String counterparty;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
