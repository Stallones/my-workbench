package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 工价分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class WorkRatePageReqVO extends PageParam {

    @Schema(description = "范围类型：WORKER/TEAM/WORK_TYPE/PROJECT", example = "WORKER")
    private String scopeType;

    @Schema(description = "范围编号", example = "1024")
    private Long scopeId;

    @Schema(description = "工种编号，0 表示不限工种", example = "0")
    private Long workTypeId;

    @Schema(description = "状态：0 正常，20 停用", example = "0")
    private Integer status;

    @Schema(description = "生效日期，查询该日期有效的工价版本", example = "2026-11-18")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;

}
