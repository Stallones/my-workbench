package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 收支明细总账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class FundLedgerLinePageReqVO extends PageParam {

    @Schema(description = "账户编号，为空时查看全部账户", example = "1024")
    private Long accountId;

    @Schema(description = "项目编号（只过滤展示行与本期合计，不影响账户余额）", example = "4096")
    private Long projectId;

    @Schema(description = "开始日期（含）", example = "2026-11-01")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate beginDate;

    @Schema(description = "结束日期（含）", example = "2026-11-30")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate endDate;

    @Schema(description = "方向：IN 收入 / OUT 支出", example = "IN")
    private String direction;

    @Schema(description = "来源类型：OPENING/PURCHASE_PAYMENT/PROJECT_RECEIPT/SALARY/REIMBURSE/MACHINE_PAYMENT/PROJECT_PAYMENT/TRANSFER/OTHER；TRANSFER 匹配转入+转出，OTHER 匹配其他收入+其他支出", example = "TRANSFER")
    private String sourceType;

    @Schema(description = "关键字，匹配单号/来源名称/对方/备注", example = "SK20261118")
    private String keyword;

}
