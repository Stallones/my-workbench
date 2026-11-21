package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockMetricsRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockReconciliationRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.enums.BoqMaterialSourceEnum;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 库存台账")
@RestController
@RequestMapping("/erp/stock-ledger")
@Validated
public class ErpStockLedgerController {

    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpStockReconciliationService reconciliationService;
    @Resource
    private ErpBoqItemService boqItemService;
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
        Map<Long, ErpBoqItemDO> boqItemMap = convertMap(
                boqItemService.getBoqItemList(convertSet(pageResult.getList(),
                        ErpProjectStockRespVO::getBoqItemId)),
                ErpBoqItemDO::getId);
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(pageResult.getList(),
                        ErpProjectStockRespVO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpWarehouseDO> warehouseMap = warehouseService.getWarehouseMap(
                convertSet(pageResult.getList(), ErpProjectStockRespVO::getWarehouseId));
        pageResult.getList().forEach(stock -> {
            ErpBoqItemDO boqItem = boqItemMap.get(stock.getBoqItemId());
            if (boqItem != null) {
                stock.setItemCode(boqItem.getItemCode());
                stock.setItemName(boqItem.getItemName());
                stock.setUnit(boqItem.getStockUnit() != null ? boqItem.getStockUnit() : boqItem.getUnit());
                stock.setSpec(boqItem.getSpec());
                stock.setMaterialSource(boqItem.getMaterialSource());
                if (BoqMaterialSourceEnum.CONTRACT.getSource().equals(boqItem.getMaterialSource())) {
                    stock.setContractQuantity(boqItem.getQuantity());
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
                    stock.getBoqItemId());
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
        return success(BeanUtils.toBean(stockLedgerService.getBatchPage(pageReqVO),
                ErpStockBatchRespVO.class));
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
        Map<Long, ErpBoqItemDO> boqItemMap = convertMap(
                boqItemService.getBoqItemList(convertSet(pageResult.getList(),
                        ErpStockLedgerRecordRespVO::getBoqItemId)),
                ErpBoqItemDO::getId);
        pageResult.getList().forEach(record -> {
            ErpBoqItemDO boqItem = boqItemMap.get(record.getBoqItemId());
            if (boqItem != null) {
                record.setItemCode(boqItem.getItemCode());
                record.setItemName(boqItem.getItemName());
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
                                                 @RequestParam("boqItemId") Long boqItemId) {
        return success(stockLedgerService.getAvailable(projectId, warehouseId, ownerType, boqItemId));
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
