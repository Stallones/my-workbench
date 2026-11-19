package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 记工明细 Response VO")
@Data
public class WorkLogItemRespVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "记工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long logId;

    @Schema(description = "记工单号", example = "WG20261118000001")
    private String logNo;

    @Schema(description = "记工单状态：0 草稿，10 已确认，20 已作废", example = "0")
    private Integer logStatus;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "记工日期", example = "2026-11-19")
    private LocalDate workDate;

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long workerId;

    @Schema(description = "工人姓名", example = "张三")
    private String workerName;

    @Schema(description = "班组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long teamId;

    @Schema(description = "工种编号", example = "4096")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "瓦工")
    private String workTypeName;

    @Schema(description = "出勤类型：FULL/HALF/LEAVE", example = "FULL")
    private String attendanceType;

    @Schema(description = "正常工时", example = "9.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时", example = "0.00")
    private BigDecimal overtimeHours;

    @Schema(description = "工价编号（历史数据）", example = "8192")
    private Long rateId;

    @Schema(description = "日工价，单位：元/天", example = "380.000000")
    private BigDecimal dailyWage;

    @Schema(description = "工价单价（日工价 ÷ 9），单位：元/小时", example = "42.222222")
    private BigDecimal unitPrice;

    @Schema(description = "加班倍率", example = "1.500000")
    private BigDecimal overtimeMultiplier;

    @Schema(description = "加班费，单位：元", example = "42.222222")
    private BigDecimal overtimePay;

    @Schema(description = "金额（正常工资 + 加班费），单位：元", example = "422.222222")
    private BigDecimal amount;

    @Schema(description = "工资单编号", example = "16384")
    private Long payrollId;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
