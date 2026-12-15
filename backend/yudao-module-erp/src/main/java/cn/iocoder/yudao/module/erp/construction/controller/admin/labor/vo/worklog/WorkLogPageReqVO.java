package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 记工单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class WorkLogPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "状态：0 草稿，10 已确认，20 已作废", example = "10")
    private Integer status;

    @Schema(description = "工位分段：PENDING_CONFIRM / WAIT_PAYROLL / IN_PAYROLL / ALL", example = "PENDING_CONFIRM")
    private String stage;

    @Schema(description = "记工日期", example = "2026-11-18")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate workDate;

    @Schema(description = "记工日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] workDateRange;

}
