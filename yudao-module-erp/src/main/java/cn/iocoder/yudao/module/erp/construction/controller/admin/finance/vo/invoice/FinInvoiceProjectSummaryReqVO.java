package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 项目开票与税费汇总 Request VO")
@Data
public class FinInvoiceProjectSummaryReqVO {

    @Schema(description = "项目编号，为空返回全部项目", example = "4096")
    private Long projectId;

    @Schema(description = "归属月份 YYYY-MM，为空不按期间过滤", example = "2026-11")
    private String periodYm;

}
