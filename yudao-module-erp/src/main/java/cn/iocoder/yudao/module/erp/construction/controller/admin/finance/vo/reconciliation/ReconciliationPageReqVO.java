package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDate;

@Schema(description = "管理后台 - 甲方对账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ReconciliationPageReqVO extends PageParam {

    @Schema(description = "对账号，模糊匹配", example = "DZ20261118000001")
    private String no;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "状态：0 草稿，10 已确认，40 已作废", example = "0")
    private Integer status;

    @Schema(description = "期间开始（查询区间下限）", example = "2026-11-01")
    private LocalDate periodStart;

    @Schema(description = "期间结束（查询区间上限）", example = "2026-11-30")
    private LocalDate periodEnd;

}
