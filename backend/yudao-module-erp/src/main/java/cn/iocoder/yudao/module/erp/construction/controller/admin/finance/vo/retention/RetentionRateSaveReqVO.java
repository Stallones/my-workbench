package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 当月质保金比率保存 Request VO（按期间 upsert）")
@Data
public class RetentionRateSaveReqVO {

    @Schema(description = "比率编号（可选，按 periodYm upsert）", example = "1024")
    private Long id;

    @Schema(description = "期间，格式 yyyy-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @NotEmpty(message = "期间不能为空")
    private String periodYm;

    @Schema(description = "质保金比率（小数，0.03 = 3%）", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.030000")
    @NotNull(message = "质保金比率不能为空")
    private BigDecimal rate;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
