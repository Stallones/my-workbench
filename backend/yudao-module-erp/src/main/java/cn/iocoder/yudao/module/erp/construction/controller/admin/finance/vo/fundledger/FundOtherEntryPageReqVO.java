package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 其他收入/支出分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class FundOtherEntryPageReqVO extends PageParam {

    @Schema(description = "单据号，模糊匹配", example = "QT20261119")
    private String no;

    @Schema(description = "资金账户编号", example = "2048")
    private Long accountId;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "方向：IN 收入 / OUT 支出", example = "IN")
    private String direction;

    @Schema(description = "收支类别", example = "利息收入")
    private String category;

    @Schema(description = "状态：10 已生效 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "收支日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] entryDate;

}
