package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - erp 餐费汇总应付单 Response VO")
@Data
public class MealSettlementRespVO {

    @Schema(description = "汇总单编号")
    private Long id;

    @Schema(description = "汇总单号（CFHZ 前缀）")
    private String no;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "收款方名称")
    private String payeeName;

    @Schema(description = "用餐开始日期")
    private LocalDate startDate;

    @Schema(description = "用餐结束日期")
    private LocalDate endDate;

    @Schema(description = "包含的餐次记录条数")
    private Integer recordCount;

    @Schema(description = "总餐次/份数")
    private Integer mealCount;

    @Schema(description = "中餐份数")
    private Integer lunchCount;

    @Schema(description = "晚餐份数")
    private Integer dinnerCount;

    @Schema(description = "应付总额（元）")
    private BigDecimal totalAmount;

    @Schema(description = "已付金额（元）")
    private BigDecimal paidAmount;

    @Schema(description = "未付金额（元）")
    private BigDecimal unpaidAmount;

    @Schema(description = "待出纳确认付款金额（元）")
    private BigDecimal pendingPaymentAmount;

    @Schema(description = "待出纳确认付款单号")
    private List<String> pendingPaymentNos;

    @Schema(description = "状态：10 已入应付")
    private Integer status;

    @Schema(description = "付款状态：0 未付 / 10 部分付款 / 20 已付清")
    private Integer paymentStatus;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "包含的每日餐费记录明细")
    private List<MealRecordRespVO> records;

}
