package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 应收账龄查询 Request VO")
@Data
public class AgingReqVO {

    @Schema(description = "基准日，为空时取当天", example = "2026-12-31")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate asOfDate;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

}
