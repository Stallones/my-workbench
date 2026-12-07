package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 收款核销明细 Response VO")
@Data
public class ReceiptAllocationRespVO {

    @Schema(description = "分配编号", example = "2048")
    private Long id;

    @Schema(description = "收款编号", example = "1024")
    private Long receiptId;

    @Schema(description = "应收编号", example = "4096")
    private Long receivableId;

    @Schema(description = "应收单号", example = "YS20261118000001")
    private String receivableNo;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "到期日", example = "2026-12-18")
    private LocalDate dueDate;

    @Schema(description = "分配金额", example = "10000.000000")
    private BigDecimal amount;

    @Schema(description = "状态：0 正常，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
