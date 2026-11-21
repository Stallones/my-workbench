package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoicePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceReceiverTypeReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinInvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 发票与税费")
@RestController
@RequestMapping("/erp/fin-invoice")
@Validated
public class ErpFinInvoiceController {

    @Resource
    private ErpFinInvoiceService finInvoiceService;

    @GetMapping("/page")
    @Operation(summary = "获得发票台账分页")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:query')")
    public CommonResult<PageResult<FinInvoiceRespVO>> getFinInvoicePage(
            @Valid FinInvoicePageReqVO pageReqVO) {
        return success(finInvoiceService.getFinInvoicePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得发票台账记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:query')")
    public CommonResult<FinInvoiceRespVO> getFinInvoice(@RequestParam("id") Long id) {
        return success(finInvoiceService.getFinInvoice(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增发票台账记录")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:create')")
    public CommonResult<Long> createFinInvoice(@Valid @RequestBody FinInvoiceSaveReqVO createReqVO) {
        return success(finInvoiceService.createFinInvoice(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改发票台账记录")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:update')")
    public CommonResult<Boolean> updateFinInvoice(@Valid @RequestBody FinInvoiceSaveReqVO updateReqVO) {
        finInvoiceService.updateFinInvoice(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除发票台账记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:delete')")
    public CommonResult<Boolean> deleteFinInvoice(@RequestParam("id") Long id) {
        finInvoiceService.deleteFinInvoice(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废发票台账记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:void')")
    public CommonResult<Boolean> voidFinInvoice(@RequestParam("id") Long id) {
        finInvoiceService.voidFinInvoice(id);
        return success(true);
    }

    @PutMapping("/update-receiver-type")
    @Operation(summary = "修改发票抬头归属（采购入库同步发票仅允许该操作）")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:update')")
    public CommonResult<Boolean> updateReceiverType(
            @Valid @RequestBody FinInvoiceReceiverTypeReqVO reqVO) {
        finInvoiceService.updateReceiverType(reqVO);
        return success(true);
    }

    @GetMapping("/project-summary")
    @Operation(summary = "获得项目开票与税费汇总")
    @PreAuthorize("@ss.hasPermission('erp:fin-invoice:query')")
    public CommonResult<List<FinInvoiceProjectSummaryRespVO>> getProjectSummary(
            FinInvoiceProjectSummaryReqVO reqVO) {
        return success(finInvoiceService.getProjectSummary(reqVO));
    }

}
