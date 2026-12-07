package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 账户期初 Response VO")
@Data
public class FundAccountOpeningRespVO {

    @Schema(description = "期初编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "付款账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long accountId;

    @Schema(description = "付款账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "期初日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-01-01")
    private LocalDate openingDate;

    @Schema(description = "期初余额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.000000")
    private BigDecimal openingBalance;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
