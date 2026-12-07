package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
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

@Tag(name = "管理后台 - erp BOQ 清单项")
@RestController
@RequestMapping("/erp/boq-item")
@Validated
public class ErpBoqItemController {

    @Resource
    private ErpBoqItemService boqItemService;

    @PostMapping("/create")
    @Operation(summary = "创建 BOQ 清单项")
    @PreAuthorize("@ss.hasPermission('erp:boq:create')")
    public CommonResult<Long> createBoqItem(@Valid @RequestBody BoqItemSaveReqVO createReqVO) {
        return success(boqItemService.createBoqItem(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 BOQ 清单项")
    @PreAuthorize("@ss.hasPermission('erp:boq:update')")
    public CommonResult<Boolean> updateBoqItem(@Valid @RequestBody BoqItemSaveReqVO updateReqVO) {
        boqItemService.updateBoqItem(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 BOQ 清单项")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:boq:delete')")
    public CommonResult<Boolean> deleteBoqItem(@RequestParam("id") Long id) {
        boqItemService.deleteBoqItem(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 BOQ 清单项")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:boq:query')")
    public CommonResult<BoqItemRespVO> getBoqItem(@RequestParam("id") Long id) {
        return success(boqItemService.getBoqItem(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得 BOQ 清单项分页")
    @PreAuthorize("@ss.hasPermission('erp:boq:query')")
    public CommonResult<PageResult<BoqItemRespVO>> getBoqItemPage(@Valid BoqItemPageReqVO pageReqVO) {
        return success(boqItemService.getBoqItemPage(pageReqVO));
    }

    @GetMapping("/list-by-contract")
    @Operation(summary = "获得合同下的 BOQ 清单项列表")
    @Parameter(name = "contractId", description = "合同编号", required = true, example = "2048")
    @Parameter(name = "onlyLeaf", description = "是否只返回叶子项", example = "true")
    @Parameter(name = "status", description = "状态", example = "0")
    @PreAuthorize("@ss.hasPermission('erp:boq:query')")
    public CommonResult<List<BoqItemSimpleRespVO>> getBoqItemListByContract(
            @RequestParam("contractId") Long contractId,
            @RequestParam(value = "onlyLeaf", required = false, defaultValue = "true") Boolean onlyLeaf,
            @RequestParam(value = "status", required = false) Integer status) {
        return success(boqItemService.getBoqItemListByContract(contractId, onlyLeaf, status));
    }

    @GetMapping("/material-list")
    @Operation(summary = "获得项目下可用的材料项列表（采购/甲供/消耗选择器）")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "4096")
    @Parameter(name = "contractId", description = "合同编号，可为空", example = "2048")
    @Parameter(name = "status", description = "状态", example = "0")
    @PreAuthorize("@ss.hasPermission('erp:boq:query')")
    public CommonResult<List<BoqItemSimpleRespVO>> getMaterialList(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "status", required = false) Integer status) {
        return success(boqItemService.getMaterialList(projectId, contractId, status));
    }

    @GetMapping("/stock-selectable-list")
    @Operation(summary = "获得库存业务可选清单项（A/B 料范围对齐）")
    @Parameter(name = "projectId", description = "项目编号", required = true, example = "4096")
    @Parameter(name = "contractId", description = "合同编号，可为空", example = "2048")
    @Parameter(name = "ownerType", description = "货主类型：A 甲供 / B 乙供", required = true, example = "B")
    @Parameter(name = "includeWork", description = "是否包含 WORK 叶子项；A 默认 true，B 默认 false",
            example = "false")
    @Parameter(name = "warehouseId", description = "现场仓编号，可为空；传入时按仓统计可用库存", example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('erp:purchase-order:query','erp:owner-supplied:query',"
            + "'erp:owner-return:query','erp:stock:query',"
            + "'erp:measurement:query','erp:boq:query')")
    public CommonResult<List<BoqItemSimpleRespVO>> getStockSelectableList(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam("ownerType") String ownerType,
            @RequestParam(value = "includeWork", required = false) Boolean includeWork,
            @RequestParam(value = "warehouseId", required = false) Long warehouseId) {
        return success(boqItemService.getStockSelectableList(projectId, contractId, ownerType, includeWork, warehouseId));
    }

}
