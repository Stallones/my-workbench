package cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Schema(description = "管理后台 - 机械台班分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class MachineShiftPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "机械编号", example = "2048")
    private Long machineId;

    @Schema(description = "供应商编号", example = "4096")
    private Long supplierId;

    @Schema(description = "租赁合同编号", example = "8192")
    private Long contractId;

    @Schema(description = "账期 YYYY-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "作业日期区间")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate[] workDate;

    @Schema(description = "状态：0 草稿 / 10 已确认 / 40 已作废", example = "10")
    private Integer status;

    @Schema(description = "是否已关联月结", example = "false")
    private Boolean settled;

}
