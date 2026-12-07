package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 工价新增/修改 Request VO")
@Data
public class WorkRateSaveReqVO {

    @Schema(description = "工价编号", example = "1024")
    private Long id;

    @Schema(description = "范围类型：WORKER/TEAM/WORK_TYPE/PROJECT", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    @NotEmpty(message = "范围类型不能为空")
    private String scopeType;

    @Schema(description = "范围编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "范围编号不能为空")
    private Long scopeId;

    @Schema(description = "工种编号，0 表示不限工种", example = "0")
    private Long workTypeId;

    @Schema(description = "单价，单位：元/小时", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000000")
    @NotNull(message = "单价不能为空")
    private BigDecimal unitPrice;

    @Schema(description = "加班倍率", example = "1.000000")
    private BigDecimal overtimeMultiplier;

    @Schema(description = "生效开始日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-01")
    @NotNull(message = "生效开始日期不能为空")
    private LocalDate effectiveFrom;

    @Schema(description = "生效结束日期，为空表示长期有效", example = "2027-10-31")
    private LocalDate effectiveTo;

    @Schema(description = "版本号", example = "1")
    private Integer version;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
