package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - erp 餐费统计 Response VO")
@Data
public class MealRecordRespVO {

    @Schema(description = "餐费记录编号")
    private Long id;

    @Schema(description = "单号")
    private String no;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "用餐日期")
    private LocalDate mealDate;

    @Schema(description = "餐次：LUNCH 中餐 / DINNER 晚餐")
    private String mealType;

    @Schema(description = "餐次名称")
    private String mealTypeName;

    @Schema(description = "餐次数/总份数")
    private Integer mealCount;

    @Schema(description = "餐标单价（元/餐）")
    private BigDecimal unitPrice;

    @Schema(description = "餐费总额（元）")
    private BigDecimal totalAmount;

    @Schema(description = "收款方名称")
    private String payeeName;

    @Schema(description = "状态：0 草稿 / 10 已入应付")
    private Integer status;

    @Schema(description = "所属餐费汇总应付单编号")
    private Long settlementId;

    @Schema(description = "所属餐费汇总应付单号")
    private String settlementNo;

    @Schema(description = "所属餐费汇总应付单包含的餐次记录数")
    private Integer settlementRecordCount;

    @Schema(description = "已付金额（元）")
    private BigDecimal paidAmount;

    @Schema(description = "未付金额（元）")
    private BigDecimal unpaidAmount;

    @Schema(description = "付款状态：0 未付 / 10 部分付款 / 20 已付清")
    private Integer paymentStatus;

    @Schema(description = "登记人用户编号")
    private Long recorderUserId;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "用餐工人明细")
    private List<MealRecordItemRespVO> items;

}
