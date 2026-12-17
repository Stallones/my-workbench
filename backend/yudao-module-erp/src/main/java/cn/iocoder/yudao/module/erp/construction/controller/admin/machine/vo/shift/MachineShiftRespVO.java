package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 机械台班 Response VO")
@Data
public class MachineShiftRespVO {

    @Schema(description = "台班编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "台班单号", example = "TB20261121000001")
    private String no;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "项目名称", example = "三车间安装工程")
    private String projectName;

    @Schema(description = "机械编号", example = "2048")
    private Long machineId;

    @Schema(description = "机械编号", example = "JX20261121000001")
    private String machineNo;

    @Schema(description = "机械名称", example = "25T汽车吊")
    private String machineName;

    @Schema(description = "供应商编号", example = "4096")
    private Long supplierId;

    @Schema(description = "供应商名称", example = "某某机械租赁")
    private String supplierName;

    @Schema(description = "租赁合同编号", example = "8192")
    private Long contractId;

    @Schema(description = "租赁合同编号", example = "HT20261121000001")
    private String contractNo;

    @Schema(description = "作业日期", example = "2026-11-21")
    private LocalDate workDate;

    @Schema(description = "账期 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "台班天数", example = "1.000000")
    private BigDecimal shiftDays;

    @Schema(description = "日租单价", example = "1200.000000")
    private BigDecimal dailyRate;

    @Schema(description = "台班金额", example = "1200.000000")
    private BigDecimal amount;

    @Schema(description = "已付金额", example = "0.000000")
    private BigDecimal paidAmount;

    @Schema(description = "未付金额", example = "1200.000000")
    private BigDecimal unpaidAmount;

    @Schema(description = "同机同日超 1 天确认标志", example = "false")
    private Boolean overtimeConfirmed;

    @Schema(description = "同机同日超 1 天原因", example = "夜间加班")
    private String overtimeReason;

    @Schema(description = "机手/联系人", example = "张师傅")
    private String operatorName;

    @Schema(description = "作业内容/部位摘要", example = "3 号厂房吊装")
    private String workContent;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "状态名称", example = "已确认")
    private String statusName;

    @Schema(description = "月结单编号", example = "512")
    private Long settlementId;

    @Schema(description = "月结单号", example = "JXJS20261121000001")
    private String settlementNo;

    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "确认人用户编号")
    private Long confirmUserId;

    @Schema(description = "确认人", example = "admin")
    private String confirmedBy;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
