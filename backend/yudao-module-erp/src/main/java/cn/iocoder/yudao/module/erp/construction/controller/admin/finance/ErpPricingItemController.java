package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingCategoryCountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFacetRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFilterOptionsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingSyncRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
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

@Tag(name = "管理后台 - erp 统一口径计价清单")
@RestController
@RequestMapping("/erp/construction/pricing-item")
@Validated
public class ErpPricingItemController {

    @Resource
    private ErpPricingItemService pricingItemService;

    @PostMapping("/create")
    @Operation(summary = "新增合同外计价项")
    @PreAuthorize("@ss.hasPermission('erp:pricing:create')")
    public CommonResult<Long> createPricingItem(@Valid @RequestBody PricingItemSaveReqVO createReqVO) {
        return success(pricingItemService.createPricingItem(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改计价项（合同内锁定编码/单位/数量/单价）")
    @PreAuthorize("@ss.hasPermission('erp:pricing:update')")
    public CommonResult<Boolean> updatePricingItem(@Valid @RequestBody PricingItemSaveReqVO updateReqVO) {
        pricingItemService.updatePricingItem(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除合同外计价项")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:pricing:delete')")
    public CommonResult<Boolean> deletePricingItem(@RequestParam("id") Long id) {
        pricingItemService.deletePricingItem(id);
        return success(true);
    }

    @PostMapping("/sync-from-boq")
    @Operation(summary = "从合同清单同步未入库的合同工作项（只读合同清单）")
    @Parameter(name = "contractId", description = "合同编号", required = true, example = "2048")
    @PreAuthorize("@ss.hasPermission('erp:pricing:sync')")
    public CommonResult<PricingSyncRespVO> syncFromContractBoq(@RequestParam("contractId") Long contractId) {
        return success(pricingItemService.syncFromContractBoq(contractId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得计价项详情")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:pricing:query')")
    public CommonResult<PricingItemRespVO> getPricingItem(@RequestParam("id") Long id) {
        return success(pricingItemService.getPricingItem(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得计价清单分页")
    @PreAuthorize("@ss.hasPermission('erp:pricing:query')")
    public CommonResult<PageResult<PricingItemRespVO>> getPricingItemPage(@Valid PricingItemPageReqVO pageReqVO) {
        return success(pricingItemService.getPricingItemPage(pageReqVO));
    }

    @GetMapping("/filter-options")
    @Operation(summary = "获得多维筛选选项")
    @PreAuthorize("@ss.hasPermission('erp:pricing:query')")
    public CommonResult<PricingFilterOptionsRespVO> getFilterOptions(PricingItemPageReqVO reqVO) {
        return success(pricingItemService.getFilterOptions(reqVO));
    }

    @GetMapping("/category-counts")
    @Operation(summary = "获得项目/合同/分类条目数统计（供左侧树展示）")
    @PreAuthorize("@ss.hasPermission('erp:pricing:query')")
    public CommonResult<List<PricingCategoryCountRespVO>> getCategoryCounts() {
        return success(pricingItemService.getCategoryCounts());
    }

    @GetMapping("/facets")
    @Operation(summary = "获得多维联动轻量聚合元组（供前端内存联动筛选）")
    @PreAuthorize("@ss.hasPermission('erp:pricing:query')")
    public CommonResult<List<PricingFacetRespVO>> getFacets(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId) {
        return success(pricingItemService.getFacets(projectId, contractId));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得启用计价清单精简列表（供计量/变更/返工统一选品）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:pricing:query','erp:measurement:query','erp:change-order:query','erp:rework:query')")
    public CommonResult<List<PricingItemSimpleRespVO>> getPricingItemSimpleList(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "scopeType", required = false) String scopeType,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(pricingItemService.getPricingItemSimpleList(
                projectId, contractId, scopeType, category, keyword));
    }

}
