package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目成本 Response VO")
@Data
public class ProjectCostRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "成本类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "LABOR")
    private String costType;

    @Schema(description = "成本科目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long costCodeId;

    @Schema(description = "成本科目名称", example = "人工费")
    private String costCodeName;

    @Schema(description = "来源类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PAYROLL")
    private String sourceType;

    @Schema(description = "来源单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long sourceId;

    @Schema(description = "来源单据号", example = "CGDD20261121000001")
    private String sourceNo;

    @Schema(description = "来源单据明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long sourceItemId;

    @Schema(description = "过账版本（单据反审核重审时递增）", example = "0")
    private Integer postingVersion;

    @Schema(description = "金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.00")
    private BigDecimal amount;

    @Schema(description = "业务日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    private LocalDate businessDate;

    @Schema(description = "方向：1 正向，-1 反向", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer direction;

    @Schema(description = "被冲销的成本编号", example = "1024")
    private Long reversalOf;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
