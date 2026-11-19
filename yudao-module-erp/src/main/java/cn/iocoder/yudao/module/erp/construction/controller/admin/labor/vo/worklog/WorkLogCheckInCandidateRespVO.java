package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 每日签到候选工人 Response VO")
@Data
public class WorkLogCheckInCandidateRespVO {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long workerId;

    @Schema(description = "工人工号", requiredMode = Schema.RequiredMode.REQUIRED, example = "GR20261118000001")
    private String workerNo;

    @Schema(description = "工人姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    private String workerName;

    @Schema(description = "工种编号", example = "2048")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "木工")
    private String workTypeName;

    @Schema(description = "日工价，单位：元/天：已签到取记录工价，否则取有效默认日工价", example = "350.000000")
    private BigDecimal dailyWage;

    @Schema(description = "是否已签到", example = "false")
    private Boolean checked;

    @Schema(description = "已签到时对应的记工明细编号", example = "4096")
    private Long itemId;

    @Schema(description = "出勤类型：FULL/HALF/LEAVE", example = "FULL")
    private String attendanceType;

    @Schema(description = "正常工时", example = "9.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时", example = "0.00")
    private BigDecimal overtimeHours;

    @Schema(description = "加班费，单位：元", example = "0.000000")
    private BigDecimal overtimePay;

    @Schema(description = "当日合计，单位：元", example = "350.000000")
    private BigDecimal amount;

}
