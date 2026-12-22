package cn.iocoder.yudao.module.erp.controller.admin.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInInvoiceSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRegisterInvoiceReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpPreviousBStockRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - ERP 采购入库")
@RestController
@RequestMapping("/erp/purchase-in")
@Validated
public class ErpPurchaseInController {

    @Resource
    private ErpPurchaseInService purchaseInService;
    @Resource
    private ErpSupplierService supplierService;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;

    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/create")
    @Operation(summary = "创建采购入库")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:create')")
    public CommonResult<Long> createPurchaseIn(@Valid @RequestBody ErpPurchaseInSaveReqVO createReqVO) {
        return success(purchaseInService.createPurchaseIn(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新采购入库")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:update')")
    public CommonResult<Boolean> updatePurchaseIn(@Valid @RequestBody ErpPurchaseInSaveReqVO updateReqVO) {
        purchaseInService.updatePurchaseIn(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "更新采购入库的状态", description = "审核时可顺手核销当前现场仓前批 B 料结存；已入库单退回已收口至应付台账")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:update-status')")
    public CommonResult<Boolean> updatePurchaseInStatus(
            @RequestParam("id") Long id,
            @RequestParam("status") Integer status,
            @RequestParam(value = "clearPreviousItemIds", required = false) List<Long> clearPreviousItemIds,
            @RequestParam(value = "clearPreviousBoqItemIds", required = false) List<Long> clearPreviousBoqItemIds) {
        if (ErpAuditStatus.PROCESS.getStatus().equals(status)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
        }
        List<Long> clearIds = CollUtil.isNotEmpty(clearPreviousItemIds) ? clearPreviousItemIds : clearPreviousBoqItemIds;
        purchaseInService.updatePurchaseInStatus(id, status, clearIds);
        return success(true);
    }

    @PostMapping("/return-to-order")
    @Operation(summary = "退回采购订单", description = "仅待入库单可直接退回采购订单；已入库须由财务在应付台账退回")
    @Parameter(name = "id", description = "采购入库编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:update-status')")
    public CommonResult<Boolean> returnPurchaseInToOrder(@RequestParam("id") Long id) {
        purchaseInService.returnPendingPurchaseInToOrder(id);
        return success(true);
    }

    @GetMapping("/previous-b-stock")
    @Operation(summary = "获得本次采购入库涉及的 B 料旧结存")
    @Parameter(name = "id", description = "采购入库编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:update-status')")
    public CommonResult<List<ErpPreviousBStockRespVO>> getPreviousBStock(@RequestParam("id") Long id) {
        return success(purchaseInService.getPreviousBStock(id));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除采购入库")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:delete')")
    public CommonResult<Boolean> deletePurchaseIn(@RequestParam("ids") List<Long> ids) {
        purchaseInService.deletePurchaseIn(ids);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得采购入库")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:query')")
    public CommonResult<ErpPurchaseInRespVO> getPurchaseIn(@RequestParam("id") Long id) {
        ErpPurchaseInDO purchaseIn = purchaseInService.getPurchaseIn(id);
        if (purchaseIn == null) {
            return success(null);
        }
        List<ErpPurchaseInItemDO> purchaseInItemList = purchaseInService.getPurchaseInItemListByInId(id);
        Map<Long, ErpPurchaseCatalogDO> catalogMap = loadCatalogMap(purchaseInItemList);
        return success(BeanUtils.toBean(purchaseIn, ErpPurchaseInRespVO.class, purchaseInVO -> {
            List<ErpPurchaseInRespVO.Item> itemVOs = BeanUtils.toBean(purchaseInItemList, ErpPurchaseInRespVO.Item.class);
            fillItemSpecAndInKey(itemVOs, purchaseIn.getNo(), catalogMap);
            purchaseInVO.setItems(itemVOs);
            purchaseInVO.setRemainingPayableAmount(
                    remainingPayableAmount(purchaseIn.getTotalPrice(), purchaseIn.getPaymentPrice()));
        }));
    }

    @GetMapping("/page")
    @Operation(summary = "获得采购入库分页")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:query')")
    public CommonResult<PageResult<ErpPurchaseInRespVO>> getPurchaseInPage(@Valid ErpPurchaseInPageReqVO pageReqVO) {
        PageResult<ErpPurchaseInDO> pageResult = purchaseInService.getPurchaseInPage(pageReqVO);
        return success(buildPurchaseInVOPageResult(pageResult));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得采购入库票税汇总", description = "按分页筛选条件汇总已审核入库单")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:query')")
    public CommonResult<ErpPurchaseInInvoiceSummaryRespVO> getPurchaseInSummary(
            @Valid ErpPurchaseInPageReqVO pageReqVO) {
        return success(purchaseInService.getPurchaseInInvoiceSummary(pageReqVO));
    }

    @PostMapping("/register-invoice")
    @Operation(summary = "采购入库登记收票", description = "仅补录票税信息，不改动库存与成本")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:register-invoice')")
    public CommonResult<Boolean> registerPurchaseInInvoice(
            @Valid @RequestBody ErpPurchaseInRegisterInvoiceReqVO reqVO) {
        purchaseInService.registerPurchaseInInvoice(reqVO);
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出采购入库 Excel")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPurchaseInExcel(@Valid ErpPurchaseInPageReqVO pageReqVO,
                                    HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ErpPurchaseInRespVO> list = buildPurchaseInVOPageResult(purchaseInService.getPurchaseInPage(pageReqVO)).getList();
        // 导出 Excel
        ExcelUtils.write(response, "采购入库.xls", "数据", ErpPurchaseInRespVO.class, list);
    }

    private PageResult<ErpPurchaseInRespVO> buildPurchaseInVOPageResult(PageResult<ErpPurchaseInDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        // 1.1 入库项
        List<ErpPurchaseInItemDO> purchaseInItemList = purchaseInService.getPurchaseInItemListByInIds(
                convertSet(pageResult.getList(), ErpPurchaseInDO::getId));
        Map<Long, List<ErpPurchaseInItemDO>> purchaseInItemMap = convertMultiMap(purchaseInItemList, ErpPurchaseInItemDO::getInId);
        Map<Long, ErpPurchaseCatalogDO> catalogMap = loadCatalogMap(purchaseInItemList);
        // 1.2 供应商信息
        Map<Long, ErpSupplierDO> supplierMap = supplierService.getSupplierMap(
                convertSet(pageResult.getList(), ErpPurchaseInDO::getSupplierId));
        // 1.4 管理员信息
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(pageResult.getList(), purchaseIn -> Long.parseLong(purchaseIn.getCreator())));
        // 2. 开始拼接
        return BeanUtils.toBean(pageResult, ErpPurchaseInRespVO.class, purchaseIn -> {
            List<ErpPurchaseInRespVO.Item> itemVOs = BeanUtils.toBean(purchaseInItemMap.get(purchaseIn.getId()), ErpPurchaseInRespVO.Item.class);
            fillItemSpecAndInKey(itemVOs, purchaseIn.getNo(), catalogMap);
            purchaseIn.setItems(itemVOs);
            purchaseIn.setItemNames(CollUtil.join(purchaseIn.getItems(), "，", ErpPurchaseInRespVO.Item::getItemName));
            purchaseIn.setRemainingPayableAmount(
                    remainingPayableAmount(purchaseIn.getTotalPrice(), purchaseIn.getPaymentPrice()));
            MapUtils.findAndThen(supplierMap, purchaseIn.getSupplierId(), supplier -> purchaseIn.setSupplierName(supplier.getName()));
            MapUtils.findAndThen(userMap, Long.parseLong(purchaseIn.getCreator()), user -> purchaseIn.setCreatorName(user.getNickname()));
        });
    }

    /**
     * 待结清金额 = 含税总额 - 已付金额，负数按 0 展示。
     */
    private static BigDecimal remainingPayableAmount(BigDecimal totalPrice, BigDecimal paymentPrice) {
        BigDecimal total = totalPrice != null ? totalPrice : BigDecimal.ZERO;
        BigDecimal paid = paymentPrice != null ? paymentPrice : BigDecimal.ZERO;
        return total.subtract(paid).max(BigDecimal.ZERO);
    }

    private Map<Long, ErpPurchaseCatalogDO> loadCatalogMap(List<ErpPurchaseInItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyMap();
        }
        return purchaseCatalogService.getPurchaseCatalogMap(
                convertSet(items, ErpPurchaseInItemDO::getCatalogId));
    }

    private void fillItemSpecAndInKey(List<ErpPurchaseInRespVO.Item> items, String inNo,
                                      Map<Long, ErpPurchaseCatalogDO> catalogMap) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        items.forEach(item -> {
            if (StrUtil.isBlank(item.getSpec()) && item.getCatalogId() != null) {
                ErpPurchaseCatalogDO catalog = catalogMap.get(item.getCatalogId());
                if (catalog != null) {
                    item.setSpec(catalog.getSpec());
                }
            }
            item.setInKey(StrUtil.blankToDefault(item.getInKey(),
                    inNo + "-" + StrUtil.blankToDefault(item.getItemCode(), String.valueOf(item.getId()))));
        });
    }

}