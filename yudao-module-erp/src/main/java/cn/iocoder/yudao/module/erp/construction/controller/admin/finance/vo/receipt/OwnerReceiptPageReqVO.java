package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 甲方收款分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class OwnerReceiptPageReqVO extends PageParam {

    @Schema(description = "收款单号，模糊匹配", example = "SK20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "收款类型：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER", example = "PROGRESS")
    private String receiptType;

    @Schema(description = "结算方式：CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER", example = "CASH")
    private String settlementType;

    @Schema(description = "状态：0 草稿，10 已过账，40 已作废", example = "10")
    private Integer status;

    @Schema(description = "收款日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] receiptDate;

}
