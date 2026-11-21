package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 单机机械成本统计 Request VO")
@Data
public class MachineCostSummaryReqVO {

    @Schema(description = "项目编号，为空统计全部项目", example = "1024")
    private Long projectId;

    @Schema(description = "账期 YYYY-MM，为空统计全部月份", example = "2026-11")
    private String periodYm;

}
