package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinLoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 借支")
@RestController
@RequestMapping("/erp/loan")
@Validated
public class ErpFinLoanController {

    @Resource
    private ErpFinLoanService finLoanService;

    @PostMapping("/create")
    @Operation(summary = "创建借支")
    @PreAuthorize("@ss.hasPermission('erp:loan:create')")
    public CommonResult<Long> createLoan(@Valid @RequestBody LoanSaveReqVO createReqVO) {
        return success(finLoanService.createLoan(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新借支")
    @PreAuthorize("@ss.hasPermission('erp:loan:update')")
    public CommonResult<Boolean> updateLoan(@Valid @RequestBody LoanSaveReqVO updateReqVO) {
        finLoanService.updateLoan(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除借支")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:loan:delete')")
    public CommonResult<Boolean> deleteLoan(@RequestParam("id") Long id) {
        finLoanService.deleteLoan(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得借支")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:loan:query')")
    public CommonResult<LoanRespVO> getLoan(@RequestParam("id") Long id) {
        return success(finLoanService.getLoan(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得借支分页")
    @PreAuthorize("@ss.hasPermission('erp:loan:query')")
    public CommonResult<PageResult<LoanRespVO>> getLoanPage(@Valid LoanPageReqVO pageReqVO) {
        return success(finLoanService.getLoanPage(pageReqVO));
    }

    @PostMapping("/pay")
    @Operation(summary = "借支放款")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:loan:pay')")
    public CommonResult<Boolean> payLoan(@RequestParam("id") Long id) {
        finLoanService.payLoan(id);
        return success(true);
    }

}
