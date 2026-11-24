package cn.iocoder.yudao.module.erp.controller.admin.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSimpleRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - ERP 采购清单")
@RestController
@RequestMapping("/erp/purchase-catalog")
@Validated
public class ErpPurchaseCatalogController {

    private static final int PRICE_SCALE = 6;

    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpSupplierService supplierService;

    @PostMapping("/create")
    @Operation(summary = "创建采购清单")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:create')")
    public CommonResult<Long> createPurchaseCatalog(@Valid @RequestBody ErpPurchaseCatalogSaveReqVO createReqVO) {
        return success(purchaseCatalogService.createPurchaseCatalog(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新采购清单")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:update')")
    public CommonResult<Boolean> updatePurchaseCatalog(@Valid @RequestBody ErpPurchaseCatalogSaveReqVO updateReqVO) {
        purchaseCatalogService.updatePurchaseCatalog(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新采购清单状态")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:update')")
    public CommonResult<Boolean> updatePurchaseCatalogStatus(@RequestParam("id") Long id,
                                                             @RequestParam("status") Integer status) {
        purchaseCatalogService.updatePurchaseCatalogStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除采购清单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:delete')")
    public CommonResult<Boolean> deletePurchaseCatalog(@RequestParam("id") Long id) {
        purchaseCatalogService.deletePurchaseCatalog(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得采购清单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:query')")
    public CommonResult<ErpPurchaseCatalogRespVO> getPurchaseCatalog(@RequestParam("id") Long id) {
        return success(buildRespVOList(List.of(purchaseCatalogService.getPurchaseCatalog(id))).get(0));
    }

    @GetMapping("/page")
    @Operation(summary = "获得采购清单分页")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:query')")
    public CommonResult<PageResult<ErpPurchaseCatalogRespVO>> getPurchaseCatalogPage(
            @Valid ErpPurchaseCatalogPageReqVO pageReqVO) {
        PageResult<ErpPurchaseCatalogDO> pageResult = purchaseCatalogService.getPurchaseCatalogPage(pageReqVO);
        return success(new PageResult<>(buildRespVOList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得采购清单精简列表", description = "专供订单选材与子表只读列表")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:query')")
    public CommonResult<List<ErpPurchaseCatalogSimpleRespVO>> getPurchaseCatalogSimpleList(
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) Integer status) {
        List<ErpPurchaseCatalogDO> list = purchaseCatalogService.getPurchaseCatalogSimpleList(
                supplierId, keyword, status);
        return success(BeanUtils.toBean(list, ErpPurchaseCatalogSimpleRespVO.class));
    }

    @GetMapping("/list-by-supplier")
    @Operation(summary = "获得指定供应商的物料清单完整列表", description = "供同供应商清单抽屉展开查看，避免受分页上限限制")
    @PreAuthorize("@ss.hasPermission('erp:purchase-catalog:query')")
    public CommonResult<List<ErpPurchaseCatalogRespVO>> getPurchaseCatalogListBySupplier(
            @RequestParam("supplierId") Long supplierId,
            @RequestParam(value = "status", required = false) Integer status) {
        List<ErpPurchaseCatalogDO> list = purchaseCatalogService.getPurchaseCatalogListBySupplierId(
                supplierId, status);
        return success(buildRespVOList(list));
    }

    private List<ErpPurchaseCatalogRespVO> buildRespVOList(List<ErpPurchaseCatalogDO> list) {
        if (CollUtil.isEmpty(list)) {
            return List.of();
        }
        Map<Long, ErpSupplierDO> supplierMap = supplierService.getSupplierMap(
                convertSet(list, ErpPurchaseCatalogDO::getSupplierId));
        return BeanUtils.toBean(list, ErpPurchaseCatalogRespVO.class, vo -> {
            MapUtils.findAndThen(supplierMap, vo.getSupplierId(),
                    supplier -> vo.setSupplierName(supplier.getName()));
            vo.setRefUnitPriceTaxIncl(calcTaxIncl(vo.getRefUnitPrice(), vo.getDefaultTaxPercent()));
        });
    }

    private static BigDecimal calcTaxIncl(BigDecimal refUnitPrice, BigDecimal taxPercent) {
        BigDecimal price = refUnitPrice != null ? refUnitPrice : BigDecimal.ZERO;
        BigDecimal tax = taxPercent != null ? taxPercent : BigDecimal.ZERO;
        return price.multiply(BigDecimal.ONE.add(
                tax.divide(BigDecimal.valueOf(100), PRICE_SCALE, RoundingMode.HALF_UP)))
                .setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }

}
