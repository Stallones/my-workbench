package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 收付款出纳池分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class CashSettlementPageReqVO extends PageParam {

    @Schema(description = "方向：RECEIPT 收款 / PAYMENT 付款", example = "RECEIPT")
    private String direction;

    @Schema(description = "统一确认状态：0 待确认，10 已确认，40 已退回/已作废", example = "0")
    private Integer status;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "关键字：单号/往来方/源单号", example = "SK202611")
    private String keyword;

    @Schema(description = "业务日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] bizDate;

}
