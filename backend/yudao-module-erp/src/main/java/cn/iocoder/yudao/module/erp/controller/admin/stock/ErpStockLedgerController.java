package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockMetricsRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockReconciliationRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockReconciliationService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 库存台账")
@RestController
@RequestMapping("/erp/stock-ledger")
@Validated
public class ErpStockLedgerController {

    private static final Set<Integer> INBOUND_BIZ_TYPES = Set.of(70, 71, 90, 91, 120, 121);

    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpStockReconciliationService reconciliationService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpSupplierService supplierService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWarehouseService warehouseService;

    @GetMapping("/stock-page")
    @Operation(summary = "获得项目库存分页")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<PageResult<ErpProjectStockRespVO>> getProjectStockPage(
            @Valid ErpProjectStockPageReqVO pageReqVO) {
        PageResult<ErpProjectStockRespVO> pageResult = BeanUtils.toBean(
                stockLedgerService.getProjectStockPage(pageReqVO), ErpProjectStockRespVO.class);
        if (pageResult.getList().isEmpty()) {
            return success(pageResult);
        }
        Set<Long> pricingIds = new java.util.HashSet<>();
        Set<Long> catalogIds = new java.util.HashSet<>();
        Set<Long> legacyBoqIds = new java.util.HashSet<>();
        for (ErpProjectStockRespVO stock : pageResult.getList()) {
            String source = StrUtil.isNotBlank(stock.getItemSource())
                    ? stock.getItemSource()
                    : ErpStockItemSourceEnum.resolveByOwnerType(stock.getOwnerType());
            Long itemId = stock.getItemId() != null ? stock.getItemId() : stock.getBoqItemId();
            stock.setItemSource(source);
            stock.setItemId(itemId);
            if (itemId == null) {
                continue;
            }
            if (ErpStockItemSourceEnum.PRICING.getSource().equals(source)) {
                pricingIds.add(itemId);
            } else if (ErpStockItemSourceEnum.CATALOG.getSource().equals(source)) {
                catalogIds.add(itemId);
            } else {
                legacyBoqIds.add(itemId);
            }
        }
        Map<Long, ErpPricingItemDO> pricingMap = pricingIds.isEmpty() ? Collections.emptyMap()
                : pricingItemService.getPricingItemMap(pricingIds);
        Map<Long, ErpPurchaseCatalogDO> catalogMap = catalogIds.isEmpty() ? Collections.emptyMap()
                : purchaseCatalogService.getPurchaseCatalogMap(catalogIds);
        Map<Long, ErpSupplierDO> supplierMap = catalogMap.isEmpty() ? Collections.emptyMap()
                : supplierService.getSupplierMap(convertSet(catalogMap.values(), ErpPurchaseCatalogDO::getSupplierId));
        Map<Long, ErpArchiveLookupMapper.ArchiveItemRow> boqItemMap = legacyBoqIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(archiveLookupMapper.selectBoqItemsIncludingDeleted(legacyBoqIds),
                        ErpArchiveLookupMapper.ArchiveItemRow::getId);
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(pageResult.getList(),
                        ErpProjectStockRespVO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpWarehouseDO> warehouseMap = warehouseService.getWarehouseMap(
                convertSet(pageResult.getList(), ErpProjectStockRespVO::getWarehouseId));
        pageResult.getList().forEach(stock -> {
            String source = stock.getItemSource();
            Long itemId = stock.getItemId();
            if (ErpStockItemSourceEnum.PRICING.getSource().equals(source) && itemId != null) {
                ErpPricingItemDO pricing = pricingMap.get(itemId);
                if (pricing != null) {
                    stock.setItemCode(pricing.getCode());
                    stock.setItemName(pricing.getName());
                    stock.setUnit(pricing.getUnit());
                    stock.setSpec(ErpPricingItemService.buildSnapshotSpec(pricing));
                    stock.setCategory(pricing.getCategory());
                    stock.setScopeType(pricing.getScopeType());
                    stock.setMaterialSource("CONTRACT");
                    stock.setContractQuantity(pricing.getQuantity());
                }
            } else if (ErpStockItemSourceEnum.CATALOG.getSource().equals(source) && itemId != null) {
                ErpPurchaseCatalogDO catalog = catalogMap.get(itemId);
                if (catalog != null) {
                    stock.setItemCode(catalog.getCode());
                    stock.setItemName(catalog.getName());
                    stock.setUnit(catalog.getUnit());
                    stock.setSpec(catalog.getSpec());
                    stock.setCategory(catalog.getCategory());
                    stock.setMaterialSource("PURCHASE");
                    ErpSupplierDO supplier = catalog.getSupplierId() != null
                            ? supplierMap.get(catalog.getSupplierId()) : null;
                    if (supplier != null) {
                        stock.setSupplierName(supplier.getName());
                    }
                }
            } else if (itemId != null) {
                ErpArchiveLookupMapper.ArchiveItemRow boqItem = boqItemMap.get(itemId);
                if (boqItem != null) {
                    stock.setItemCode(boqItem.getCode());
                    stock.setItemName(boqItem.getName());
                    stock.setUnit(boqItem.getUnit());
                    stock.setSpec(boqItem.getSpec());
                    stock.setMaterialSource(boqItem.getMaterialSource());
                    if ("CONTRACT".equals(boqItem.getMaterialSource())) {
                        stock.setContractQuantity(boqItem.getQuantity());
                    }
                }
            }
            ErpProjectDO project = projectMap.get(stock.getProjectId());
            if (project != null) {
                stock.setProjectName(project.getName());
            }
            ErpWarehouseDO warehouse = warehouseMap.get(stock.getWarehouseId());
            if (warehouse != null) {
                stock.setWarehouseName(warehouse.getName());
            }
            ErpProjectStockMetricsRespVO metrics = stockLedgerService.getProjectStockMetrics(
                    stock.getProjectId(), stock.getWarehouseId(), stock.getOwnerType(),
                    source, itemId);
            stock.setTotalInCount(metrics.getTotalInCount());
            stock.setTotalReturnCount(metrics.getTotalReturnCount());
            stock.setTotalConsumeCount(metrics.getTotalConsumeCount());
            stock.setValuationAmount(metrics.getValuationAmount());
        });
        return success(pageResult);
    }

    @GetMapping("/stock-summary")
    @Operation(summary = "获得项目库存汇总（A/B 在库品种数、B 料结存估值）")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<ErpStockSummaryRespVO> getStockSummary(
            @Valid ErpProjectStockPageReqVO pageReqVO) {
        return success(stockLedgerService.getStockSummary(pageReqVO));
    }

    @GetMapping("/batch-page")
    @Operation(summary = "获得库存批次分页")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<PageResult<ErpStockBatchRespVO>> getBatchPage(
            @Valid ErpStockBatchPageReqVO pageReqVO) {
        PageResult<ErpStockBatchRespVO> pageResult = BeanUtils.toBean(
                stockLedgerService.getBatchPage(pageReqVO), ErpStockBatchRespVO.class);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(pageResult);
        }
        List<ErpStockBatchItemDO> allItems = stockLedgerService.getBatchItemList(
                convertSet(pageResult.getList(), ErpStockBatchRespVO::getId));
        Long filterItemId = pageReqVO.getItemId() != null ? pageReqVO.getItemId() : pageReqVO.getBoqItemId();
        String filterItemSource = pageReqVO.getItemSource();
        List<ErpStockBatchItemDO> filteredItems = allItems == null ? Collections.emptyList()
                : (filterItemId == null && StrUtil.isBlank(filterItemSource) ? allItems : allItems.stream()
                .filter(item -> (filterItemId == null || Objects.equals(
                        item.getItemId() != null ? item.getItemId() : item.getBoqItemId(), filterItemId))
                        && (StrUtil.isBlank(filterItemSource)
                        || Objects.equals(item.getItemSource(), filterItemSource)))
                .toList());
        Map<Long, List<ErpStockBatchItemDO>> itemMap = convertMultiMap(filteredItems,
                ErpStockBatchItemDO::getBatchId);
        pageResult.getList().forEach(vo -> vo.setItems(BeanUtils.toBean(
                itemMap.getOrDefault(vo.getId(), Collections.emptyList()),
                ErpStockBatchRespVO.Item.class)));
        return success(pageResult);
    }

    @GetMapping("/batch-get")
    @Operation(summary = "获得库存批次及明细")
    @Parameter(name = "id", description = "批次编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<ErpStockBatchRespVO> getBatch(@RequestParam("id") Long id) {
        ErpStockBatchDO batch = stockLedgerService.getBatch(id);
        if (batch == null) {
            return success(null);
        }
        ErpStockBatchRespVO respVO = BeanUtils.toBean(batch, ErpStockBatchRespVO.class);
        respVO.setItems(BeanUtils.toBean(stockLedgerService.getBatchItemList(id),
                ErpStockBatchRespVO.Item.class));
        return success(respVO);
    }

    @GetMapping("/consumption-page")
    @Operation(summary = "获得工程量消耗台账分页")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<PageResult<ErpConsumptionRespVO>> getConsumptionPage(
            @Valid ErpConsumptionPageReqVO pageReqVO) {
        return success(BeanUtils.toBean(stockLedgerService.getConsumptionPage(pageReqVO),
                ErpConsumptionRespVO.class));
    }

    @GetMapping("/record-page")
    @Operation(summary = "获得库存流水分页")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<PageResult<ErpStockLedgerRecordRespVO>> getRecordPage(
            @Valid ErpStockLedgerRecordPageReqVO pageReqVO) {
        PageResult<ErpStockLedgerRecordRespVO> pageResult = BeanUtils.toBean(
                stockLedgerService.getRecordPage(pageReqVO), ErpStockLedgerRecordRespVO.class);
        Set<Long> pricingIds = new java.util.HashSet<>();
        Set<Long> catalogIds = new java.util.HashSet<>();
        Set<Long> boqIds = new java.util.HashSet<>();
        Set<Long> inboundBatchIds = new java.util.HashSet<>();
        for (ErpStockLedgerRecordRespVO record : pageResult.getList()) {
            if (record.getBatchId() != null && INBOUND_BIZ_TYPES.contains(record.getBizType())) {
                inboundBatchIds.add(record.getBatchId());
            }
            Long itemId = record.getItemId() != null ? record.getItemId() : record.getBoqItemId();
            if (itemId == null) {
                continue;
            }
            String source = StrUtil.isNotBlank(record.getItemSource())
                    ? record.getItemSource()
                    : ErpStockItemSourceEnum.resolveByOwnerType(record.getOwnerType());
            if (ErpStockItemSourceEnum.PRICING.getSource().equals(source)) {
                pricingIds.add(itemId);
            } else if (ErpStockItemSourceEnum.CATALOG.getSource().equals(source)) {
                catalogIds.add(itemId);
            } else {
                boqIds.add(itemId);
            }
        }
        Map<Long, ErpStockBatchDO> inboundBatchMap = inboundBatchIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(stockLedgerService.getBatchList(inboundBatchIds),
                ErpStockBatchDO::getId);
        Map<Long, ErpArchiveLookupMapper.ArchiveItemRow> pricingMap = pricingIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(archiveLookupMapper.selectPricingItemsIncludingDeleted(pricingIds),
                ErpArchiveLookupMapper.ArchiveItemRow::getId);
        Map<Long, ErpArchiveLookupMapper.ArchiveItemRow> catalogMap = catalogIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(archiveLookupMapper.selectPurchaseCatalogsIncludingDeleted(catalogIds),
                ErpArchiveLookupMapper.ArchiveItemRow::getId);
        Map<Long, ErpArchiveLookupMapper.ArchiveItemRow> boqItemMap = boqIds.isEmpty()
                ? Collections.emptyMap()
                : convertMap(archiveLookupMapper.selectBoqItemsIncludingDeleted(boqIds),
                ErpArchiveLookupMapper.ArchiveItemRow::getId);
        pageResult.getList().forEach(record -> {
            if (record.getBatchId() != null && INBOUND_BIZ_TYPES.contains(record.getBizType())) {
                ErpStockBatchDO batch = inboundBatchMap.get(record.getBatchId());
                if (batch != null) {
                    record.setTruckNo(batch.getTruckNo());
                    record.setRemark(batch.getRemark());
                }
            }
            Long itemId = record.getItemId() != null ? record.getItemId() : record.getBoqItemId();
            if (itemId == null) {
                return;
            }
            String source = StrUtil.isNotBlank(record.getItemSource())
                    ? record.getItemSource()
                    : ErpStockItemSourceEnum.resolveByOwnerType(record.getOwnerType());
            if (ErpStockItemSourceEnum.PRICING.getSource().equals(source)) {
                ErpArchiveLookupMapper.ArchiveItemRow pricing = pricingMap.get(itemId);
                if (pricing != null) {
                    record.setItemCode(pricing.getCode());
                    record.setItemName(pricing.getName());
                }
            } else if (ErpStockItemSourceEnum.CATALOG.getSource().equals(source)) {
                ErpArchiveLookupMapper.ArchiveItemRow catalog = catalogMap.get(itemId);
                if (catalog != null) {
                    record.setItemCode(catalog.getCode());
                    record.setItemName(catalog.getName());
                }
            } else {
                ErpArchiveLookupMapper.ArchiveItemRow boqItem = boqItemMap.get(itemId);
                if (boqItem != null) {
                    record.setItemCode(boqItem.getCode());
                    record.setItemName(boqItem.getName());
                }
            }
        });
        return success(pageResult);
    }

    @GetMapping("/available")
    @Operation(summary = "获得项目现场仓可用数量")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<BigDecimal> getAvailable(@RequestParam("projectId") Long projectId,
                                                 @RequestParam("warehouseId") Long warehouseId,
                                                 @RequestParam("ownerType") String ownerType,
                                                 @RequestParam(value = "itemSource", required = false) String itemSource,
                                                 @RequestParam(value = "itemId", required = false) Long itemId,
                                                 @RequestParam(value = "boqItemId", required = false) Long boqItemId) {
        Long effectiveItemId = itemId != null ? itemId : boqItemId;
        return success(stockLedgerService.getAvailable(projectId, warehouseId, ownerType, itemSource, effectiveItemId));
    }

    @GetMapping("/reconciliation")
    @Operation(summary = "获得库存对账报告")
    @PreAuthorize("@ss.hasPermission('erp:stock:reconcile')")
    public CommonResult<ErpStockReconciliationRespVO> getReconciliation() {
        return success(reconciliationService.getReport());
    }

    @PostMapping("/reconciliation/rebuild")
    @Operation(summary = "按批次余量重建库存聚合投影")
    @PreAuthorize("@ss.hasPermission('erp:stock:reconcile')")
    public CommonResult<Integer> rebuildStockProjection() {
        return success(reconciliationService.rebuildProjection());
    }

}
