package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 账户转账 Response VO")
@Data
public class FundAccountTransferRespVO {

    @Schema(description = "转账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "转账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ZZ20261119000001")
    private String no;

    @Schema(description = "转出账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long fromAccountId;

    @Schema(description = "转出账户名称", example = "基本户")
    private String fromAccountName;

    @Schema(description = "转入账户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long toAccountId;

    @Schema(description = "转入账户名称", example = "备用金")
    private String toAccountName;

    @Schema(description = "转账日期", example = "2026-11-19")
    private LocalDate transferDate;

    @Schema(description = "转账金额，单位：元", example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "状态：10 已生效 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
