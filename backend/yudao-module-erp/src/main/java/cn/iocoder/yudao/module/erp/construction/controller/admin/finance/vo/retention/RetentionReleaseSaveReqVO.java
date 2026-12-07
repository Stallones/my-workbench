package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 质保金释放单新增/修改 Request VO")
@Data
public class RetentionReleaseSaveReqVO {

    @Schema(description = "释放单编号（修改时必填）", example = "1024")
    private Long id;

    @Schema(description = "质保金台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "质保金台账编号不能为空")
    private Long retentionId;

    @Schema(description = "释放日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-06-30")
    @NotNull(message = "释放日期不能为空")
    private LocalDate releaseDate;

    @Schema(description = "释放类型：PARTIAL 部分释放，FULL 全部释放", requiredMode = Schema.RequiredMode.REQUIRED, example = "PARTIAL")
    @NotEmpty(message = "释放类型不能为空")
    private String releaseType;

    @Schema(description = "释放金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.000000")
    @NotNull(message = "释放金额不能为空")
    private BigDecimal amount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
