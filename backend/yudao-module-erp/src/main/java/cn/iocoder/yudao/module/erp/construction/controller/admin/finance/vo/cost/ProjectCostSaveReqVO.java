package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 项目成本新增 Request VO")
@Data
public class ProjectCostSaveReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "成本类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "LABOR")
    @NotEmpty(message = "成本类型不能为空")
    private String costType;

    @Schema(description = "成本科目编号，0 表示未指定", example = "0")
    private Long costCodeId;

    @Schema(description = "来源类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PAYROLL")
    @NotEmpty(message = "来源类型不能为空")
    private String sourceType;

    @Schema(description = "来源单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "来源单据编号不能为空")
    private Long sourceId;

    @Schema(description = "来源单据明细编号，0 表示无明细", example = "0")
    private Long sourceItemId;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.00")
    @NotNull(message = "金额不能为空")
    private BigDecimal amount;

    @Schema(description = "业务日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "业务日期不能为空")
    private LocalDate businessDate;

    @Schema(description = "来源单据过账版本，反审核重审递增；不传默认 0", example = "1")
    private Integer postingVersion;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
