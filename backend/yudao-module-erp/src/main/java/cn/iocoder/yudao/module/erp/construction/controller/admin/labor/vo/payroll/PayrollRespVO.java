package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 工资单 Response VO")
@Data
@ExcelIgnoreUnannotated
public class PayrollRespVO {

    @Schema(description = "工资单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("工资单编号")
    private Long id;

    @Schema(description = "工资单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "GZ20261118000001")
    @ExcelProperty("工资单号")
    private String no;

    @Schema(description = "工资月份", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @ExcelProperty("工资月份")
    private String periodYm;

    @Schema(description = "范围类型：ALL/PROJECT/TEAM", example = "ALL")
    @ExcelProperty("范围类型")
    private String scopeType;

    @Schema(description = "范围编号", example = "1024")
    private Long scopeId;

    @Schema(description = "范围名称", example = "全部")
    @ExcelProperty("范围名称")
    private String scopeName;

    @Schema(description = "状态：0 草稿，10 已确认，20 已发放，30 已作废", example = "10")
    @ExcelProperty("状态")
    private Integer status;

    @Schema(description = "是否扣税", example = "false")
    @ExcelProperty("是否扣税")
    private Boolean taxEnabled;

    @Schema(description = "正常工时合计", example = "100.00")
    @ExcelProperty("正常工时合计")
    private BigDecimal totalNormalHours;

    @Schema(description = "加班工时合计", example = "10.00")
    @ExcelProperty("加班工时合计")
    private BigDecimal totalOvertimeHours;

    @Schema(description = "应发合计，单位：元", example = "3000.000000")
    @ExcelProperty("应发合计")
    private BigDecimal totalGrossAmount;

    @Schema(description = "税额合计，单位：元", example = "0.000000")
    @ExcelProperty("税额合计")
    private BigDecimal totalTaxAmount;

    @Schema(description = "借支冲销合计，单位：元", example = "0.000000")
    @ExcelProperty("借支冲销合计")
    private BigDecimal totalLoanOffsetAmount;

    @Schema(description = "扣款合计，单位：元", example = "0.000000")
    @ExcelProperty("扣款合计")
    private BigDecimal totalDeductionAmount;

    @Schema(description = "实发合计，单位：元", example = "3000.000000")
    @ExcelProperty("实发合计")
    private BigDecimal totalNetAmount;

    @Schema(description = "已付金额，单位：元", example = "0.000000")
    @ExcelProperty("已付金额")
    private BigDecimal paidAmount;

    @Schema(description = "待出纳确认付款单占用金额", example = "1000.00")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "待出纳确认付款单号列表")
    private List<String> pendingPaymentNos;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "备注", example = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "工资明细")
    private List<PayrollItemRespVO> items;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
