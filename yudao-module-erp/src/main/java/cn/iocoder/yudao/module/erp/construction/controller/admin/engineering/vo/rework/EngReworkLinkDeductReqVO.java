package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 返工关联扣款/追偿 Request VO")
@Data
public class EngReworkLinkDeductReqVO {

    @Schema(description = "返工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "返工单编号不能为空")
    private Long reworkId;

    @Schema(description = "关联扣款/赔款单据类型", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "OTHER_ENTRY")
    @NotEmpty(message = "扣款来源类型不能为空")
    private String sourceType;

    @Schema(description = "关联扣款/赔款单据编号", example = "2048")
    private Long sourceId;

    @Schema(description = "本次追偿/扣款金额", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "100.000000")
    @NotNull(message = "追偿/扣款金额不能为空")
    private BigDecimal amount;

    @Schema(description = "追溯备注", example = "供应商现金赔付")
    private String note;

}
