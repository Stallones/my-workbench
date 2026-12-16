package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpAttendanceMealMatrixService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 考勤就餐汇总矩阵")
@RestController
@RequestMapping("/erp/construction/labor/attendance-meal-matrix")
@Validated
public class ErpAttendanceMealMatrixController {

    @Resource
    private ErpAttendanceMealMatrixService attendanceMealMatrixService;

    @GetMapping("/monthly")
    @Operation(summary = "查询项目月度考勤就餐汇总矩阵")
    @PreAuthorize("@ss.hasPermission('erp:attendance-meal-matrix:query')")
    public CommonResult<AttendanceMealMatrixRespVO> getMonthlyMatrix(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "month", required = false) String month) {
        return success(attendanceMealMatrixService.getMonthlyMatrix(projectId, month));
    }

}
