package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 工资单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class PayrollPageReqVO extends PageParam {

    @Schema(description = "工资月份，格式 yyyy-MM", example = "2026-11")
    private String periodYm;

    @Schema(description = "范围类型：ALL/PROJECT/TEAM", example = "ALL")
    private String scopeType;

    @Schema(description = "范围编号", example = "1024")
    private Long scopeId;

    @Schema(description = "状态：0 草稿，10 已确认，20 已发放，30 已作废", example = "10")
    private Integer status;

}
