package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 甲供退回")
@RestController
@RequestMapping("/erp/owner-return")
@Validated
public class ErpOwnerReturnController {

    @Resource
    private ErpOwnerReturnService ownerReturnService;
    @Resource
    private ErpCustomerService customerService;
    @Resource
    private ErpPricingItemService pricingItemService;

    @PostMapping("/create")
    @Operation(summary = "创建甲供退回单")
    @PreAuthorize("@ss.hasPermission('erp:owner-return:create')")
    public CommonResult<Long> createOwnerReturn(@Valid @RequestBody ErpOwnerReturnSaveReqVO createReqVO) {
        return success(ownerReturnService.createOwnerReturn(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新甲供退回单（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:owner-return:update')")
    public CommonResult<Boolean> updateOwnerReturn(@Valid @RequestBody ErpOwnerReturnSaveReqVO updateReqVO) {
        ownerReturnService.updateOwnerReturn(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "审核/反审核甲供退回单")
    @PreAuthorize("@ss.hasPermission('erp:owner-return:update-status')")
    public CommonResult<Boolean> updateOwnerReturnStatus(@RequestParam("id") Long id,
                                                         @RequestParam("status") Integer status) {
        ownerReturnService.updateOwnerReturnStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除甲供退回单（仅草稿）")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('erp:owner-return:delete')")
    public CommonResult<Boolean> deleteOwnerReturn(@RequestParam("ids") List<Long> ids) {
        ownerReturnService.deleteOwnerReturn(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得甲供退回单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:owner-return:query')")
    public CommonResult<ErpOwnerReturnRespVO> getOwnerReturn(@RequestParam("id") Long id) {
        ErpStockOutDO stockOut = ownerReturnService.getOwnerReturn(id);
        if (stockOut == null) {
            return success(null);
        }
        ErpCustomerDO customer = customerService.getCustomer(stockOut.getCustomerId());
        ErpOwnerReturnRespVO respVO = BeanUtils.toBean(stockOut, ErpOwnerReturnRespVO.class);
        if (customer != null) {
            respVO.setCustomerName(customer.getName());
        }
        List<ErpOwnerReturnRespVO.Item> items = BeanUtils.toBean(
                ownerReturnService.getOwnerReturnItemListByOutId(id),
                ErpOwnerReturnRespVO.Item.class);
        Map<Long, ErpPricingItemDO> pricingItemMap = pricingItemService.getPricingItemMap(
                convertSet(items, ErpOwnerReturnRespVO.Item::getPricingItemId));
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
    @Operation(summary = "获得甲供退回单分页")
    @PreAuthorize("@ss.hasPermission('erp:owner-return:query')")
    public CommonResult<PageResult<ErpOwnerReturnRespVO>> getOwnerReturnPage(
            @Valid ErpOwnerReturnPageReqVO pageReqVO) {
        PageResult<ErpStockOutDO> pageResult = ownerReturnService.getOwnerReturnPage(pageReqVO);
        Map<Long, ErpCustomerDO> customerMap = customerService.getCustomerMap(
                convertSet(pageResult.getList(), ErpStockOutDO::getCustomerId));
        return success(BeanUtils.toBean(pageResult, ErpOwnerReturnRespVO.class, vo -> {
            ErpCustomerDO customer = customerMap.get(vo.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
        }));
    }

}
