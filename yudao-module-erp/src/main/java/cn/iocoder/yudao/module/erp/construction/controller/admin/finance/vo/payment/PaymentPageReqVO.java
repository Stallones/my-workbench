package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 付款单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class PaymentPageReqVO extends PageParam {

    @Schema(description = "付款单号", example = "FK20261118000001")
    private String no;

    @Schema(description = "付款类型：SALARY/REIMBURSE/LOAN/SUBCONTRACT/PREPAY/TAX/OTHER/PURCHASE/MACHINE", example = "PURCHASE")
    private String paymentType;

    @Schema(description = "收款对象类型：WORKER/TEAM/EMPLOYEE/SUPPLIER/SUBCONTRACTOR/OTHER", example = "WORKER")
    private String payeeType;

    @Schema(description = "收款对象编号", example = "2048")
    private Long payeeId;

    @Schema(description = "付款账户编号", example = "1024")
    private Long accountId;

    @Schema(description = "状态：0 草稿，10 已审批，20 已过账，30 失败，40 已作废", example = "20")
    private Integer status;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "批次号", example = "B20261118")
    private String batchNo;

    @Schema(description = "付款日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] paymentDate;

}
