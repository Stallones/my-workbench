package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 借支分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class LoanPageReqVO extends PageParam {

    @Schema(description = "借款人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
    private String borrowerType;

    @Schema(description = "借款人编号", example = "2048")
    private Long borrowerId;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "状态：0 待放款，10 已放款，20 部分冲销，30 已结清，40 已作废", example = "10")
    private Integer status;

    @Schema(description = "借款日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] loanDate;

}
