package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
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
    private ErpBoqItemService boqItemService;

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
        Map<Long, ErpBoqItemDO> boqItemMap = cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap(
                boqItemService.getBoqItemList(convertSet(items, ErpOwnerSuppliedInRespVO.Item::getBoqItemId)),
                ErpBoqItemDO::getId);
        items.forEach(item -> {
            ErpBoqItemDO boqItem = boqItemMap.get(item.getBoqItemId());
            if (boqItem != null) {
                item.setSpec(boqItem.getSpec());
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
