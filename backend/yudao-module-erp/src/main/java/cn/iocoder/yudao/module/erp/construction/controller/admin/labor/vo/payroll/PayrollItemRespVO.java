package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 工资明细 Response VO")
@Data
public class PayrollItemRespVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工资单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long payrollId;

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long workerId;

    @Schema(description = "工人姓名", example = "张三")
    private String workerName;

    @Schema(description = "班组编号", example = "2048")
    private Long teamId;

    @Schema(description = "班组名称", example = "瓦工一班")
    private String teamName;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "工种编号", example = "8192")
    private Long workTypeId;

    @Schema(description = "工种名称", example = "瓦工")
    private String workTypeName;

    @Schema(description = "正常工时", example = "9.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时", example = "0.00")
    private BigDecimal overtimeHours;

    @Schema(description = "工时金额，单位：元", example = "270.000000")
    private BigDecimal workAmount;

    @Schema(description = "计薪方式快照：DAILY / MONTHLY", example = "DAILY")
    private String payMode;

    @Schema(description = "项目工费合计，单位：元", example = "270.000000")
    private BigDecimal projectWorkAmount;

    @Schema(description = "公共月薪合计，单位：元", example = "0.000000")
    private BigDecimal overheadWorkAmount;

    @Schema(description = "归属项目摘要", example = "项目A 5,400.00 / 公司（公共费用） 12,000.00")
    private String projectSummary;

    @Schema(description = "项目拆解明细列表")
    private List<PayrollItemAllocRespVO> allocs;

    @Schema(description = "报销并入金额，单位：元", example = "0.000000")
    private BigDecimal reimburseAmount;

    @Schema(description = "应发金额，单位：元", example = "270.000000")
    private BigDecimal grossAmount;

    @Schema(description = "借支冲销金额，单位：元", example = "0.000000")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "扣款金额，单位：元", example = "0.000000")
    private BigDecimal deductionAmount;

    @Schema(description = "个税类型：NONE/SALARY/LABOR", example = "SALARY")
    private String taxType;

    @Schema(description = "应纳税所得额，单位：元", example = "270.000000")
    private BigDecimal taxableAmount;

    @Schema(description = "税额，单位：元", example = "0.00")
    private BigDecimal taxAmount;

    @Schema(description = "实发金额，单位：元", example = "270.000000")
    private BigDecimal netAmount;

    @Schema(description = "开户行", example = "工商银行")
    private String bankName;

    @Schema(description = "开户支行全称快照", example = "中国建设银行股份有限公司沙洋支行")
    private String bankBranchName;

    @Schema(description = "联行号（CNAPS）快照", example = "105538300304")
    private String bankUnionNo;

    @Schema(description = "银行卡号", example = "622202********1234")
    private String bankAccount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
