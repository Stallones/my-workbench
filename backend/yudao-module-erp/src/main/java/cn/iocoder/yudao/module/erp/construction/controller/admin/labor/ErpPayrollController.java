package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollGenerateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll.PayrollUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 工资")
@RestController
@RequestMapping("/erp/payroll")
@Validated
public class ErpPayrollController {

    @Resource
    private ErpPayrollService payrollService;

    @PostMapping("/create")
    @Operation(summary = "生成工资单")
    @PreAuthorize("@ss.hasPermission('erp:payroll:create')")
    public CommonResult<Long> createPayroll(@Valid @RequestBody PayrollGenerateReqVO createReqVO) {
        return success(payrollService.createPayroll(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新工资单")
    @PreAuthorize("@ss.hasPermission('erp:payroll:update')")
    public CommonResult<Boolean> updatePayroll(@Valid @RequestBody PayrollUpdateReqVO updateReqVO) {
        payrollService.updatePayroll(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除工资单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:payroll:delete')")
    public CommonResult<Boolean> deletePayroll(@RequestParam("id") Long id) {
        payrollService.deletePayroll(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得工资单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payroll:query')")
    public CommonResult<PayrollRespVO> getPayroll(@RequestParam("id") Long id) {
        return success(payrollService.getPayroll(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得工资单分页")
    @PreAuthorize("@ss.hasPermission('erp:payroll:query')")
    public CommonResult<PageResult<PayrollRespVO>> getPayrollPage(@Valid PayrollPageReqVO pageReqVO) {
        return success(payrollService.getPayrollPage(pageReqVO));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认工资单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payroll:confirm')")
    public CommonResult<Boolean> confirmPayroll(@RequestParam("id") Long id) {
        payrollService.confirmPayroll(id);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "退回工资单（已收口至应付台账）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payroll:confirm')")
    public CommonResult<Boolean> returnPayroll(@RequestParam("id") Long id) {
        throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
    }

    @PostMapping("/void")
    @Operation(summary = "作废工资单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payroll:confirm')")
    public CommonResult<Boolean> voidPayroll(@RequestParam("id") Long id) {
        payrollService.voidPayroll(id);
        return success(true);
    }

    @PostMapping("/sync-monthly-workers")
    @Operation(summary = "同步固定月薪人员到合并草稿工资单")
    @Parameter(name = "id", description = "工资单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payroll:update')")
    public CommonResult<Boolean> syncMonthlyWorkers(@RequestParam("id") Long id) {
        payrollService.syncMonthlyWorkers(id);
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出工资单 Excel")
    @PreAuthorize("@ss.hasPermission('erp:payroll:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPayrollExcel(@Valid PayrollPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<PayrollRespVO> pageResult = payrollService.getPayrollPage(pageReqVO);
        ExcelUtils.write(response, "工资单.xls", "数据", PayrollRespVO.class, pageResult.getList());
    }

}
