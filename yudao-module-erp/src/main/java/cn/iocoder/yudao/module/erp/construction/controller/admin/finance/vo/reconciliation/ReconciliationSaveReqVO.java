package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 甲方对账新增/修改 Request VO")
@Data
public class ReconciliationSaveReqVO {

    @Schema(description = "对账编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "对账号，后端自动生成，传入值会被忽略", example = "DZ20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "合同编号不能为空")
    private Long contractId;

    @Schema(description = "期间开始（含）", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-01")
    @NotNull(message = "期间开始不能为空")
    private LocalDate periodStart;

    @Schema(description = "期间结束（含）", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-30")
    @NotNull(message = "期间结束不能为空")
    private LocalDate periodEnd;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
