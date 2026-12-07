package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 应收账龄明细 Response VO")
@Data
public class AgingDetailRespVO {

    @Schema(description = "应收编号", example = "1024")
    private Long receivableId;

    @Schema(description = "应收单号", example = "YS20261118000001")
    private String no;

    @Schema(description = "客户编号", example = "512")
    private Long customerId;

    @Schema(description = "客户名称", example = "某某建设集团")
    private String customerName;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "到期日", example = "2026-12-20")
    private LocalDate dueDate;

    @Schema(description = "应收金额", example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "已收金额", example = "0.000000")
    private BigDecimal receivedAmount;

    @Schema(description = "未收金额", example = "1000.000000")
    private BigDecimal unreceivedAmount;

    @Schema(description = "逾期天数（未到期为 0）", example = "11")
    private Integer overdueDays;

    @Schema(description = "账龄桶：NOT_DUE/0_30/31_60/61_90/91_180/180_PLUS", example = "0_30")
    private String bucket;

    @Schema(description = "账龄桶名称", example = "0-30天")
    private String bucketName;

}
