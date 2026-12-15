package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 月度计量分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class MeasurementPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "期间 yyyy-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "状态：0 草稿，10 已申报，20 已审定，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "工位分段：IN_PROGRESS / APPROVED / ALL", example = "IN_PROGRESS")
    private String stage;

    @Schema(description = "计量日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] measureDate;

}
