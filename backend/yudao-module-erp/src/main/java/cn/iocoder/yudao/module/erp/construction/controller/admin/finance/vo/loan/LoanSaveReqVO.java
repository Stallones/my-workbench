package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 借支新增/修改 Request VO")
@Data
public class LoanSaveReqVO {

    @Schema(description = "借支编号", example = "1024")
    private Long id;

    @Schema(description = "借款人类型：WORKER/TEAM/EMPLOYEE/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    @NotEmpty(message = "借款人类型不能为空")
    private String borrowerType;

    @Schema(description = "借款人编号（OTHER 可为空）", example = "2048")
    private Long borrowerId;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "借款日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "借款日期不能为空")
    private LocalDate loanDate;

    @Schema(description = "借款金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.00")
    @NotNull(message = "借款金额不能为空")
    private BigDecimal amount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
