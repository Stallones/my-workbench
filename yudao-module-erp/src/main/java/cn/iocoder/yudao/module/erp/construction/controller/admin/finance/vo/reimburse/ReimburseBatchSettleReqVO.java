package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 报销批量核销 Request VO")
@Data
public class ReimburseBatchSettleReqVO {

    @Schema(description = "报销单编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择要核销的报销记录")
    private List<Long> ids;

    @Schema(description = "核销方式：ACCOUNT 账户打款 / LOAN_OFFSET 冲抵借支并补付", example = "ACCOUNT")
    @NotNull(message = "核销方式不能为空")
    private String settlementMode;

    @Schema(description = "出款账户编号（私户优先，允许负余额）", example = "2048")
    private Long accountId;

    @Schema(description = "冲借支总金额；未传按 0 处理", example = "500.000000")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "核销日期", example = "2026-11-23")
    private LocalDate settleDate;

    @Schema(description = "备注", example = "批量核销加油/差旅")
    private String remark;

}
