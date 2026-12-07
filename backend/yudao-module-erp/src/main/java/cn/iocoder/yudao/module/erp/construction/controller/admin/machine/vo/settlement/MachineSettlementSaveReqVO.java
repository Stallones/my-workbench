package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 机械月结新增/修改 Request VO")
@Data
public class MachineSettlementSaveReqVO {

    @Schema(description = "结算单编号", example = "1024")
    private Long id;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "供应商编号不能为空")
    private Long supplierId;

    @Schema(description = "租赁合同编号（可选）", example = "8192")
    private Long contractId;

    @Schema(description = "结算月份 YYYY-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @NotEmpty(message = "结算月份不能为空")
    private String periodYm;

    @Schema(description = "结算/入账日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-30")
    @NotNull(message = "结算日期不能为空")
    private LocalDate settleDate;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "结算明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "机械月结明细不能为空")
    @Valid
    private List<MachineSettlementItemSaveReqVO> items;

}
