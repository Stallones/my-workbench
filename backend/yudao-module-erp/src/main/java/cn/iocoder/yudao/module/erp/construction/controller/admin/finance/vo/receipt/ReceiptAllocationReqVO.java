package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 已过账收款追加核销 Request VO")
@Data
public class ReceiptAllocationReqVO {

    @Schema(description = "收款编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "收款编号不能为空")
    private Long receiptId;

    @Schema(description = "核销明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "核销明细不能为空")
    @Valid
    private List<ReceiptAllocationSaveReqVO> items;

}
