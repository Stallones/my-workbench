package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivablePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReceivableActionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 应收台账")
@RestController
@RequestMapping("/erp/receivable")
@Validated
public class ErpFinReceivableController {

    @Resource
    private ErpFinReceivableService receivableService;
    @Resource
    private ErpReceivableActionService receivableActionService;

    @GetMapping("/page")
    @Operation(summary = "获得应收分页")
    @PreAuthorize("@ss.hasPermission('erp:receivable:query')")
    public CommonResult<PageResult<ReceivableRespVO>> getReceivablePage(@Valid ReceivablePageReqVO pageReqVO) {
        return success(receivableService.getReceivablePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得应收")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:receivable:query')")
    public CommonResult<ReceivableRespVO> getReceivable(@RequestParam("id") Long id) {
        return success(receivableService.getReceivable(id));
    }

    @GetMapping("/list-unreceived")
    @Operation(summary = "获得未收应收列表（分配选择器）")
    @Parameter(name = "projectId", description = "项目编号", example = "4096")
    @Parameter(name = "contractId", description = "合同编号", example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:receivable:query')")
    public CommonResult<List<ReceivableSimpleRespVO>> getUnreceivedReceivableList(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId) {
        return success(receivableService.getUnreceivedReceivableList(projectId, contractId));
    }

    @PostMapping("/create")
    @Operation(summary = "创建手工应收")
    @PreAuthorize("@ss.hasPermission('erp:receivable:create')")
    public CommonResult<Long> createManualReceivable(@Valid @RequestBody ReceivableSaveReqVO createReqVO) {
        return success(receivableService.createManualReceivable(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新手工应收")
    @PreAuthorize("@ss.hasPermission('erp:receivable:update')")
    public CommonResult<Boolean> updateReceivable(@Valid @RequestBody ReceivableSaveReqVO updateReqVO) {
        receivableService.updateReceivable(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除手工应收")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:receivable:delete')")
    public CommonResult<Boolean> deleteReceivable(@RequestParam("id") Long id) {
        receivableService.deleteReceivable(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废手工应收")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:receivable:void')")
    public CommonResult<Boolean> voidReceivable(@RequestParam("id") Long id) {
        receivableService.voidReceivable(id);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "从应收台账退回计量单")
    @PreAuthorize("@ss.hasPermission('erp:receivable:return')")
    public CommonResult<Boolean> returnReceivable(@Valid @RequestBody ReceivableReturnReqVO reqVO) {
        receivableActionService.returnReceivable(reqVO);
        return success(true);
    }

}
