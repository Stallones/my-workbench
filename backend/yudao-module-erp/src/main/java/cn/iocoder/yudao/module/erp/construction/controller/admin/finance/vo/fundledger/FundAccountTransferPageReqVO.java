package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 账户转账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class FundAccountTransferPageReqVO extends PageParam {

    @Schema(description = "转账单号，模糊匹配", example = "ZZ20261119")
    private String no;

    @Schema(description = "转账用途，模糊匹配", example = "劳务费")
    private String purpose;

    @Schema(description = "银行/客户方流水号，模糊匹配", example = "CCB2026")
    private String bankTxnNo;

    @Schema(description = "转出账户编号", example = "2048")
    private Long fromAccountId;

    @Schema(description = "转入账户编号", example = "4096")
    private Long toAccountId;

    @Schema(description = "状态：10 已生效 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "转账日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] transferDate;

}
