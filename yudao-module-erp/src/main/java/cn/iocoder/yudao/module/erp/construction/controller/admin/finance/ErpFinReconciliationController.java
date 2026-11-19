package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationAdjustmentItemReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reconciliation.ReconciliationSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 甲方对账")
@RestController
@RequestMapping("/erp/reconciliation")
@Validated
public class ErpFinReconciliationController {

    @Resource
    private ErpFinReconciliationService reconciliationService;

    @GetMapping("/page")
    @Operation(summary = "获得对账单分页")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:query')")
    public CommonResult<PageResult<ReconciliationRespVO>> getReconciliationPage(
            @Valid ReconciliationPageReqVO pageReqVO) {
        return success(reconciliationService.getReconciliationPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得对账单（含明细）")
    @Parameter(name = "id", description = "对账编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:query')")
    public CommonResult<ReconciliationRespVO> getReconciliation(@RequestParam("id") Long id) {
        return success(reconciliationService.getReconciliation(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建对账单（草稿）")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:create')")
    public CommonResult<Long> createReconciliation(@Valid @RequestBody ReconciliationSaveReqVO createReqVO) {
        return success(reconciliationService.createReconciliation(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新对账单（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:update')")
    public CommonResult<Boolean> updateReconciliation(@Valid @RequestBody ReconciliationSaveReqVO updateReqVO) {
        reconciliationService.updateReconciliation(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除对账单（仅草稿）")
    @Parameter(name = "id", description = "对账编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:delete')")
    public CommonResult<Boolean> deleteReconciliation(@RequestParam("id") Long id) {
        reconciliationService.deleteReconciliation(id);
        return success(true);
    }

    @PostMapping("/generate")
    @Operation(summary = "生成对账明细并重算期初/表头（仅草稿）")
    @Parameter(name = "id", description = "对账编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:update')")
    public CommonResult<Boolean> generateReconciliation(@RequestParam("id") Long id) {
        reconciliationService.generateReconciliation(id);
        return success(true);
    }

    @PutMapping("/update-items")
    @Operation(summary = "更新对账明细甲方金额/说明（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:update')")
    public CommonResult<Boolean> updateReconciliationItems(
            @Valid @RequestBody ReconciliationItemUpdateReqVO reqVO) {
        reconciliationService.updateReconciliationItems(reqVO);
        return success(true);
    }

    @PostMapping("/add-adjustment-item")
    @Operation(summary = "新增对账调整行（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:update')")
    public CommonResult<Long> addAdjustmentItem(
            @Valid @RequestBody ReconciliationAdjustmentItemReqVO reqVO) {
        return success(reconciliationService.addAdjustmentItem(reqVO));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认对账单（仅草稿，差异非 0 需备注）")
    @Parameter(name = "id", description = "对账编号", required = true, example = "1024")
    @Parameter(name = "comment", description = "确认意见/差异说明", example = "差异 1000 元为甲方扣款")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:confirm')")
    public CommonResult<Boolean> confirmReconciliation(
            @RequestParam("id") Long id,
            @RequestParam(value = "comment", required = false) String comment) {
        reconciliationService.confirmReconciliation(id, comment);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废对账单（仅草稿）")
    @Parameter(name = "id", description = "对账编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:reconciliation:void')")
    public CommonResult<Boolean> voidReconciliation(@RequestParam("id") Long id) {
        reconciliationService.voidReconciliation(id);
        return success(true);
    }

}
