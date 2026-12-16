package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵全表合计 Response VO")
@Data
public class AttendanceMealMatrixGrandTotalsRespVO {

    @Schema(description = "已确认合计")
    private AttendanceMealMatrixTotalsRespVO confirmed;

    @Schema(description = "未确认合计")
    private AttendanceMealMatrixTotalsRespVO unconfirmed;

}
