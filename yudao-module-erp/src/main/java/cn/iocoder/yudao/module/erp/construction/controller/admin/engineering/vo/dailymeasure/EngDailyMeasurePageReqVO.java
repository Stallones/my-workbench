package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 每日计量单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EngDailyMeasurePageReqVO extends PageParam {

    @Schema(description = "单号", example = "DJ20261123000001")
    private String no;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "现场仓编号", example = "100")
    private Long warehouseId;

    @Schema(description = "归属月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "是否已导入月度计量单")
    private Boolean measured;

    @Schema(description = "计量日期区间")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] measureDate;

}
