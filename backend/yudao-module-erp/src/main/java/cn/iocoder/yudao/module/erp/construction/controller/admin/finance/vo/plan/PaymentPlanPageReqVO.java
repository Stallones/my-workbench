package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 付款计划分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class PaymentPlanPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "计划阶段：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER", example = "PROGRESS")
    private String planStage;

    @Schema(description = "状态：0 未执行，10 已生成应收，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "到期日区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] dueDate;

}
