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

    @Schema(description = "申请人类型：WORKER/TEAM/EMPLOYEE/OTHER", example = "WORKER")
    private String applicantType;

    @Schema(description = "申请人编号", example = "2048")
    private Long applicantId;

    @Schema(description = "状态：0 草稿，10 已审批，20 已付款，30 已作废", example = "10")
    private Integer status;

    @Schema(description = "是否随工资发放", example = "false")
    private Boolean payWithSalary;

    @Schema(description = "费用类型", example = "WORKER_TRAVEL")
    private String expenseCategory;

    @Schema(description = "报销日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] reimburseDate;

}
