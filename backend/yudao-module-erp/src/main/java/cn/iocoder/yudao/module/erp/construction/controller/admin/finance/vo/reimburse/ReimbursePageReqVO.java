package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 报销单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ReimbursePageReqVO extends PageParam {

    @Schema(description = "报销单号", example = "BX20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "是否筛选未归属项目（公司公共费用）", example = "false")
    private Boolean unassignedProject;

    @Schema(description = "报销人精确姓名（左侧树节点筛选）", example = "张三")
    private String claimantNameExact;

    @Schema(description = "报销人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
    private String claimantType;

    @Schema(description = "报销人编号", example = "2048")
    private Long claimantId;

    @Schema(description = "申请人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
    private String applicantType;

    @Schema(description = "申请人编号", example = "2048")
    private Long applicantId;

    @Schema(description = "状态：0 待报销，10 已审批待付款，20 已报销，40 已作废", example = "10")
    private Integer status;

    @Schema(description = "是否随工资发放", example = "false")
    private Boolean payWithSalary;

    @Schema(description = "费用类型", example = "WORKER_TRAVEL")
    private String expenseCategory;

    @Schema(description = "报销日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] reimburseDate;

    @Schema(description = "报销人姓名", example = "张三")
    private String claimantName;

    @Schema(description = "实际消费日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] expenseDate;

    @Schema(description = "关联采购入库单编号", example = "1024")
    private Long purchaseInId;

}
