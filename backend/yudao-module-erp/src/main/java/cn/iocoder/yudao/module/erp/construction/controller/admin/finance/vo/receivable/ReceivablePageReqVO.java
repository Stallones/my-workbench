package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 应收分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ReceivablePageReqVO extends PageParam {

    @Schema(description = "应收单号，模糊匹配", example = "YS20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "来源类型：MEASUREMENT/SETTLEMENT/RETAINAGE/ADVANCE/OPENING/OTHER", example = "MEASUREMENT")
    private String sourceType;

    @Schema(description = "状态：0 待收款，10 部分收款，20 已收清，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "到期日区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] dueDate;

    @Schema(description = "工作台阶段：PENDING_PUSH 待发起收款 / IN_TRANSIT 待出纳确认 / RECEIVED 已收清 / ALL 全部", example = "PENDING_PUSH")
    private String stage;

}
