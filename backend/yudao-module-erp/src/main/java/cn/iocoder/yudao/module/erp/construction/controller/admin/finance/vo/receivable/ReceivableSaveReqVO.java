package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 应收新增/修改 Request VO")
@Data
public class ReceivableSaveReqVO {

    @Schema(description = "应收编号", example = "1024")
    private Long id;

    @Schema(description = "应收单号，后端自动生成，传入值会被忽略", example = "YS20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "来源类型：SETTLEMENT/ADVANCE/OPENING/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "SETTLEMENT")
    @NotEmpty(message = "来源类型不能为空")
    private String sourceType;

    @Schema(description = "应收日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "应收日期不能为空")
    private LocalDate receivableDate;

    @Schema(description = "到期日", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-18")
    @NotNull(message = "到期日不能为空")
    private LocalDate dueDate;

    @Schema(description = "应收金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "40000.000000")
    @NotNull(message = "应收金额不能为空")
    private BigDecimal amount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
