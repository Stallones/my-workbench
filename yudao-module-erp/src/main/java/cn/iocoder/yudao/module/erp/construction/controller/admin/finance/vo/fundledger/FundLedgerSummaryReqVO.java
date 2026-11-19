package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 资金台账汇总 Request VO")
@Data
public class FundLedgerSummaryReqVO {

    @Schema(description = "付款账户编号（为空时汇总全部账户）", example = "1024")
    private Long accountId;

    @Schema(description = "项目编号（按项目筛选 ERP 单据与 erp 付款）", example = "4096")
    private Long projectId;

    @Schema(description = "开始日期", example = "2026-11-01")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate beginDate;

    @Schema(description = "结束日期", example = "2026-11-30")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate endDate;

}
