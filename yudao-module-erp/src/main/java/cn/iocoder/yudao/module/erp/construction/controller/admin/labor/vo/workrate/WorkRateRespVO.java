package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 工价 Response VO")
@Data
public class WorkRateRespVO {

    @Schema(description = "工价编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "范围类型：WORKER/TEAM/WORK_TYPE/PROJECT", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    private String scopeType;

    @Schema(description = "范围编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long scopeId;

    @Schema(description = "范围名称", example = "张三")
    private String scopeName;

    @Schema(description = "工种编号，0 表示不限工种", example = "0")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "不限工种")
    private String workTypeName;

    @Schema(description = "单价，单位：元/小时", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000000")
    private BigDecimal unitPrice;

    @Schema(description = "加班倍率", example = "1.000000")
    private BigDecimal overtimeMultiplier;

    @Schema(description = "生效开始日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-01")
    private LocalDate effectiveFrom;

    @Schema(description = "生效结束日期，为空表示长期有效", example = "2027-10-31")
    private LocalDate effectiveTo;

    @Schema(description = "版本号", example = "1")
    private Integer version;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
