package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 借支 Response VO")
@Data
public class LoanRespVO {

    @Schema(description = "借支编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "借支单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "JZ20261118000001")
    private String no;

    @Schema(description = "借款人类型：WORKER/TEAM/EMPLOYEE/OTHER", requiredMode = Schema.RequiredMode.REQUIRED, example = "WORKER")
    private String borrowerType;

    @Schema(description = "借款人编号", example = "2048")
    private Long borrowerId;

    @Schema(description = "借款人名称", example = "张三")
    private String borrowerName;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "借款日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    private LocalDate loanDate;

    @Schema(description = "借款金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    private BigDecimal amount;

    @Schema(description = "已冲销金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.000000")
    private BigDecimal offsetAmount;

    @Schema(description = "未冲销余额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    private BigDecimal balanceAmount;

    @Schema(description = "状态：0 待放款，10 已放款，20 部分冲销，30 已结清，40 已作废", example = "10")
    private Integer status;

    @Schema(description = "付款单编号", example = "8192")
    private Long paymentId;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
