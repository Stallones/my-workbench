package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 质保金快速释放 Request VO")
@Data
public class RetentionQuickReleaseReqVO {

    @Schema(description = "质保金台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "质保金台账编号不能为空")
    private Long retentionId;

    @Schema(description = "释放金额，为空表示释放全部余额", example = "10000.000000")
    private BigDecimal amount;

    @Schema(description = "释放日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-06-30")
    @NotNull(message = "释放日期不能为空")
    private LocalDate releaseDate;

    @Schema(description = "备注", example = "质保期满释放")
    private String remark;

}
