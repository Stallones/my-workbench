package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSelectablePricingRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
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

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 甲供入库")
@RestController
@RequestMapping("/erp/owner-supplied-in")
@Validated
public class ErpOwnerSuppliedInController {

    @Resource
    private ErpOwnerSuppliedInService ownerSuppliedInService;
    @Resource
    private ErpCustomerService customerService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpStockInItemMapper stockInItemMapper;

    @PostMapping("/create")
    @Operation(summary = "创建甲供入库单")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:create')")
    public CommonResult<Long> createOwnerSuppliedIn(
            @Valid @RequestBody ErpOwnerSuppliedInSaveReqVO createReqVO) {
        return success(ownerSuppliedInService.createOwnerSuppliedIn(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新甲供入库单（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:update')")
    public CommonResult<Boolean> updateOwnerSuppliedIn(
            @Valid @RequestBody ErpOwnerSuppliedInSaveReqVO updateReqVO) {
        ownerSuppliedInService.updateOwnerSuppliedIn(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "审核/反审核甲供入库单")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:update-status')")
    public CommonResult<Boolean> updateOwnerSuppliedInStatus(@RequestParam("id") Long id,
                                                             @RequestParam("status") Integer status) {
        ownerSuppliedInService.updateOwnerSuppliedInStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除甲供入库单（仅草稿）")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:delete')")
    public CommonResult<Boolean> deleteOwnerSuppliedIn(@RequestParam("ids") List<Long> ids) {
        ownerSuppliedInService.deleteOwnerSuppliedIn(ids);
        return success(true);
    }

    @GetMapping("/selectable-list")
    @Operation(summary = "获得甲供入库可选计价清单列表")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:query')")
    public CommonResult<List<ErpOwnerSelectablePricingRespVO>> getSelectablePricingList(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "scopeType", required = false) String scopeType,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "keyword", required = false) String keyword) {
        List<PricingItemSimpleRespVO> simples = pricingItemService.getPricingItemSimpleList(
                projectId, contractId, scopeType, category, keyword);
        if (CollUtil.isEmpty(simples)) {
            return success(Collections.emptyList());
        }
        Map<Long, ErpPricingItemDO> pricingMap = pricingItemService.getPricingItemMap(
                convertSet(simples, PricingItemSimpleRespVO::getId));
        Map<Long, BigDecimal> approvedInMap = new HashMap<>();
        List<ErpStockInItemMapper.PricingCountStat> stats =
                stockInItemMapper.selectApprovedOwnerSuppliedInTotalsByPricing(projectId);
        if (CollUtil.isNotEmpty(stats)) {
            for (ErpStockInItemMapper.PricingCountStat stat : stats) {
                if (stat.getPricingItemId() != null) {
                    approvedInMap.put(stat.getPricingItemId(),
                            stat.getTotalCount() != null ? stat.getTotalCount() : BigDecimal.ZERO);
                }
            }
        }
        List<ErpOwnerSelectablePricingRespVO> result = simples.stream().map(simple -> {
            ErpPricingItemDO pricing = pricingMap.get(simple.getId());
            ErpOwnerSelectablePricingRespVO vo = new ErpOwnerSelectablePricingRespVO();
            vo.setPricingItemId(simple.getId());
            vo.setBoqItemId(pricing != null ? pricing.getBoqItemId() : simple.getBoqItemId());
            vo.setProjectId(pricing != null ? pricing.getProjectId() : projectId);
            vo.setContractId(pricing != null ? pricing.getContractId() : simple.getContractId());
            vo.setScopeType(pricing != null ? pricing.getScopeType() : simple.getScopeType());
            vo.setCategory(pricing != null ? pricing.getCategory() : simple.getCategory());
            vo.setCode(pricing != null ? pricing.getCode() : simple.getCode());
            vo.setName(pricing != null ? pricing.getName() : simple.getName());
            vo.setMaterial(pricing != null ? pricing.getMaterial() : simple.getMaterial());
            vo.setMaterialGrade(pricing != null ? pricing.getMaterialGrade() : simple.getMaterialGrade());
            vo.setConnMethod(pricing != null ? pricing.getConnMethod() : simple.getConnMethod());
            vo.setDn(pricing != null ? pricing.getDn() : simple.getDn());
            vo.setSpec(pricing != null ? ErpPricingItemService.buildSnapshotSpec(pricing) : "");
            vo.setUnit(pricing != null ? pricing.getUnit() : simple.getUnit());
            vo.setPricingQuantity(pricing != null && pricing.getQuantity() != null
                    ? pricing.getQuantity() : BigDecimal.ZERO);
            vo.setApprovedInCount(approvedInMap.getOrDefault(simple.getId(), BigDecimal.ZERO));
            vo.setDescription(pricing != null ? pricing.getDescription() : simple.getDescription());
            vo.setRemark(pricing != null ? pricing.getRemark() : "");
            return vo;
        }).toList();
        return success(result);
    }

    @GetMapping("/get")
    @Operation(summary = "获得甲供入库单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:query')")
    public CommonResult<ErpOwnerSuppliedInRespVO> getOwnerSuppliedIn(@RequestParam("id") Long id) {
        ErpStockInDO stockIn = ownerSuppliedInService.getOwnerSuppliedIn(id);
        if (stockIn == null) {
            return success(null);
        }
        ErpCustomerDO customer = customerService.getCustomer(stockIn.getCustomerId());
        ErpOwnerSuppliedInRespVO respVO = BeanUtils.toBean(stockIn, ErpOwnerSuppliedInRespVO.class);
        if (customer != null) {
            respVO.setCustomerName(customer.getName());
        }
        List<ErpOwnerSuppliedInRespVO.Item> items = BeanUtils.toBean(
                ownerSuppliedInService.getOwnerSuppliedInItemListByInId(id),
                ErpOwnerSuppliedInRespVO.Item.class);
        Map<Long, ErpPricingItemDO> pricingItemMap = pricingItemService.getPricingItemMap(
                convertSet(items, ErpOwnerSuppliedInRespVO.Item::getPricingItemId));
        items.forEach(item -> {
            ErpPricingItemDO pricing = pricingItemMap.get(item.getPricingItemId());
            if (pricing != null) {
                item.setScopeType(pricing.getScopeType());
                item.setMaterialGrade(pricing.getMaterialGrade());
                item.setConnMethod(pricing.getConnMethod());
                item.setDn(pricing.getDn());
                item.setDescription(pricing.getDescription());
                if (StrUtil.isBlank(item.getSpec())) {
                    item.setSpec(ErpPricingItemService.buildSnapshotSpec(pricing));
                }
                if (StrUtil.isBlank(item.getMaterial())) {
                    item.setMaterial(pricing.getMaterial());
                }
                if (StrUtil.isBlank(item.getCategory())) {
                    item.setCategory(pricing.getCategory());
                }
            }
        });
        respVO.setItems(items);
        return success(respVO);
    }

    @GetMapping("/page")
    @Operation(summary = "获得甲供入库单分页")
    @PreAuthorize("@ss.hasPermission('erp:owner-supplied:query')")
    public CommonResult<PageResult<ErpOwnerSuppliedInRespVO>> getOwnerSuppliedInPage(
            @Valid ErpOwnerSuppliedInPageReqVO pageReqVO) {
        PageResult<ErpStockInDO> pageResult = ownerSuppliedInService.getOwnerSuppliedInPage(pageReqVO);
        Map<Long, ErpCustomerDO> customerMap = customerService.getCustomerMap(
                convertSet(pageResult.getList(), ErpStockInDO::getCustomerId));
        return success(BeanUtils.toBean(pageResult, ErpOwnerSuppliedInRespVO.class, vo -> {
            ErpCustomerDO customer = customerMap.get(vo.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
        }));
    }

}
