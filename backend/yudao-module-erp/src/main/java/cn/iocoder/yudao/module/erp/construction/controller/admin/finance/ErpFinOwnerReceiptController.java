package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.ReceiptAllocationReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt.OwnerReceiptConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinOwnerReceiptService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 甲方收款")
@RestController
@RequestMapping({"/erp/owner-receipt", "/erp/fin-owner-receipt"})
@Validated
public class ErpFinOwnerReceiptController {

    @Resource
    private ErpFinOwnerReceiptService ownerReceiptService;

    @GetMapping("/page")
    @Operation(summary = "获得甲方收款分页")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:query')")
    public CommonResult<PageResult<OwnerReceiptRespVO>> getOwnerReceiptPage(
            @Valid OwnerReceiptPageReqVO pageReqVO) {
        return success(ownerReceiptService.getOwnerReceiptPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得甲方收款（含核销明细）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:query')")
    public CommonResult<OwnerReceiptRespVO> getOwnerReceipt(@RequestParam("id") Long id) {
        return success(ownerReceiptService.getOwnerReceipt(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建甲方收款")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:create')")
    public CommonResult<Long> createOwnerReceipt(@Valid @RequestBody OwnerReceiptSaveReqVO createReqVO) {
        return success(ownerReceiptService.createOwnerReceipt(createReqVO));
    }

    @PostMapping("/create-and-post")
    @Operation(summary = "创建并过账甲方收款（一步）")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:create') and @ss.hasPermission('erp:owner-receipt:post')")
    public CommonResult<Long> createAndPostOwnerReceipt(@Valid @RequestBody OwnerReceiptSaveReqVO createReqVO) {
        return success(ownerReceiptService.createAndPostOwnerReceipt(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新甲方收款（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:update')")
    public CommonResult<Boolean> updateOwnerReceipt(@Valid @RequestBody OwnerReceiptSaveReqVO updateReqVO) {
        ownerReceiptService.updateOwnerReceipt(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除甲方收款（仅草稿）")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:delete')")
    public CommonResult<Boolean> deleteOwnerReceipt(@RequestParam("id") Long id) {
        ownerReceiptService.deleteOwnerReceipt(id);
        return success(true);
    }

    @PostMapping("/post")
    @Operation(summary = "过账甲方收款")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:post')")
    public CommonResult<Boolean> postOwnerReceipt(@RequestParam("id") Long id) {
        ownerReceiptService.postOwnerReceipt(id);
        return success(true);
    }

    @PostMapping("/confirm-post")
    @Operation(summary = "出纳确认收款并过账")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:post')")
    public CommonResult<Boolean> confirmPostOwnerReceipt(
            @Valid @RequestBody OwnerReceiptConfirmReqVO reqVO) {
        ownerReceiptService.confirmPostOwnerReceipt(reqVO);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "出纳退回甲方收款")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:post') or @ss.hasPermission('erp:owner-receipt:void')")
    public CommonResult<Boolean> returnOwnerReceipt(
            @Valid @RequestBody CashSettlementReturnReqVO reqVO) {
        ownerReceiptService.returnOwnerReceipt(reqVO);
        return success(true);
    }

    @PostMapping("/allocate")
    @Operation(summary = "已过账收款追加核销")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:allocate')")
    public CommonResult<Boolean> allocateOwnerReceipt(@Valid @RequestBody ReceiptAllocationReqVO reqVO) {
        ownerReceiptService.allocateOwnerReceipt(reqVO);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废甲方收款")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:owner-receipt:void')")
    public CommonResult<Boolean> voidOwnerReceipt(@RequestParam("id") Long id) {
        ownerReceiptService.voidOwnerReceipt(id);
        return success(true);
    }

}
