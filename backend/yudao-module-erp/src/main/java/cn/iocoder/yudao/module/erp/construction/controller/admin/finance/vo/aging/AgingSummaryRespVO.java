package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 应收账龄汇总 Response VO")
@Data
public class AgingSummaryRespVO {

    @Schema(description = "基准日", example = "2026-12-31")
    private LocalDate asOfDate;

    @Schema(description = "应收金额合计", example = "10000.000000")
    private BigDecimal totalAmount;

    @Schema(description = "已收金额合计", example = "4000.000000")
    private BigDecimal totalReceivedAmount;

    @Schema(description = "未收金额合计", example = "6000.000000")
    private BigDecimal totalUnreceivedAmount;

    @Schema(description = "账龄桶（固定 6 个，按未收金额汇总）")
    private List<AgingBucketVO> buckets;

    @Schema(description = "质保金余额合计（不进账龄桶）", example = "60000.000000")
    private BigDecimal retentionBalance;

    @Schema(description = "质保金台账明细")
    private List<RetentionAgingItemRespVO> retentionItems;

}
