package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 当月质保金比率 Response VO")
@Data
public class RetentionRateRespVO {

    @Schema(description = "比率编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "期间，格式 yyyy-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    private String periodYm;

    @Schema(description = "质保金比率（小数，0.03 = 3%）", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.030000")
    private BigDecimal rate;

    @Schema(description = "状态：0 启用，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
