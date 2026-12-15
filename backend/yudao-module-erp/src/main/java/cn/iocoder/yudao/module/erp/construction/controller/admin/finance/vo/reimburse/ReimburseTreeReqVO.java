package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 报销左侧树统计 Request VO")
@Data
public class ReimburseTreeReqVO {

    @Schema(description = "状态：0 待报销，10 已审批待付款，20 已报销，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "费用类型", example = "FUEL")
    private String expenseCategory;

    @Schema(description = "实际消费日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] expenseDate;

}
