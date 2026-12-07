package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 发票台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class FinInvoicePageReqVO extends PageParam {

    @Schema(description = "内部编号，模糊匹配", example = "FP20261122000001")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "发票方向：QUAL_TO_OWNER/SELF_TO_QUAL/SUPPLIER_IN", example = "QUAL_TO_OWNER")
    private String direction;

    @Schema(description = "受票方：OWNER/QUAL_COMPANY/SELF", example = "QUAL_COMPANY")
    private String receiverType;

    @Schema(description = "发票类型：NORMAL/SPECIAL", example = "SPECIAL")
    private String invoiceType;

    @Schema(description = "发票号码，模糊匹配", example = "25112000000012345678")
    private String invoiceNo;

    @Schema(description = "状态：20 已生效，40 已作废", example = "20")
    private Integer status;

    @Schema(description = "归属月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "开票日期区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] invoiceDate;

}
