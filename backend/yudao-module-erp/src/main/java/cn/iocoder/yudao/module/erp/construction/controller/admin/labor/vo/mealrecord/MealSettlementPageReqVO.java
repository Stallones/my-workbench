package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - erp 餐费汇总应付单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class MealSettlementPageReqVO extends PageParam {

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "汇总单号")
    private String no;

    @Schema(description = "结算截至日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] dateRange;

    @Schema(description = "收款方名称")
    private String payeeName;

    @Schema(description = "付款状态：0 未付 / 10 部分付款 / 20 已付清")
    private Integer paymentStatus;

}
