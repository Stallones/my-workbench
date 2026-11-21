package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 机械月结分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class MachineSettlementPageReqVO extends PageParam {

    @Schema(description = "结算单号", example = "JXJS20261121000001")
    private String no;

    @Schema(description = "供应商编号", example = "4096")
    private Long supplierId;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "结算月份 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 15 部分付款 / 20 已付清 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "结算日期区间")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] settleDate;

}
