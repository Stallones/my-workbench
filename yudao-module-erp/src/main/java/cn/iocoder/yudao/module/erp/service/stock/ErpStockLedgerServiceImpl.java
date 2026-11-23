package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpPricingItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockMetricsRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordAggregateDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseCatalogMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockConsumptionCorrectCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEASUREMENT_CONSUMPTION_REVERSE_FAIL;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.MEASUREMENT_CONSUMPTION_STOCK_SHORTAGE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * 库存总账 Service 实现
 *
 * 锁序：来源单据 → BOQ 行（id 升序）→ erp_stock（boq/warehouse/owner 升序）
 * → 批次头（arrival_date,batch.id 升序）→ 批次明细（batch_item.id 升序）。
 */
@Service
@Validated
public class ErpStockLedgerServiceImpl implements ErpStockLedgerService {

    private static final int QUANTITY_SCALE = 6;
    private static final int AMOUNT_SCALE = 6;
    private static final String DIRECTION_IN = "IN";
    private static final String DIRECTION_OUT = "OUT";
    private static final String OWNER_TYPE_A = "A";

    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockRecordMapper stockRecordMapper;
    @Resource
    private ErpStockBatchMapper batchMapper;
    @Resource
    private ErpStockBatchItemMapper batchItemMapper;
    @Resource
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Resource
    private ErpBoqItemService boqItemService;
    @Resource
    private ErpPricingItemService pricingItemService;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpBoqItemMapper boqItemMapper;
    @Resource
    private ErpPricingItemMapper pricingItemMapper;
    @Resource
    private ErpPurchaseCatalogMapper purchaseCatalogMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void post(ErpStockPostCmd cmd) {
        validatePostCmd(cmd);
        boolean inbound = DIRECTION_IN.equals(cmd.getDirection());
        List<ErpStockPostItem> items = new ArrayList<>(cmd.getItems());
        items.sort(Comparator.comparing(ErpStockPostItem::getItemSource)
                .thenComparing(ErpStockPostItem::getItemId)
                .thenComparing(ErpStockPostItem::getSourceItemId));

        // 1. 按 (itemSource, itemId, owner) 升序锁定聚合行；首次并发用 INSERT ON CONFLICT DO NOTHING
        Map<String, ErpStockDO> stockMap = lockStockRows(cmd, items);
        // 2. 入库：一条来源单据一条批次头，明细按物料来源行
        if (inbound) {
            postInbound(cmd, items, stockMap);
        } else {
            postOutbound(cmd, items, stockMap);
        }
    }

    private Map<String, ErpStockDO> lockStockRows(ErpStockPostCmd cmd, List<ErpStockPostItem> items) {
        Map<String, ErpStockDO> stockMap = new LinkedHashMap<>();
        Map<String, ErpStockPostItem> keyRep = new LinkedHashMap<>();
        for (ErpStockPostItem item : items) {
            String key = buildStockKey(item.getItemSource(), item.getItemId(), cmd.getOwnerType());
            keyRep.putIfAbsent(key, item);
        }
        Set<String> keys = new TreeSet<>(keyRep.keySet());
        for (String key : keys) {
            ErpStockPostItem rep = keyRep.get(key);
            stockMapper.insertStockIfAbsent(rep.getItemSource(), rep.getItemId(), rep.getBoqItemId(),
                    cmd.getProjectId(), cmd.getOwnerType(), cmd.getWarehouseId());
            ErpStockDO stock = stockMapper.selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(
                    rep.getItemSource(), rep.getItemId(), cmd.getWarehouseId(), cmd.getOwnerType());
            if (stock == null) {
                throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
            }
            stockMap.put(key, stock);
        }
        return stockMap;
    }

    private void postInbound(ErpStockPostCmd cmd, List<ErpStockPostItem> items,
                             Map<String, ErpStockDO> stockMap) {
        // 1. 来源唯一批次
        if (batchMapper.selectActiveBySource(cmd.getSourceType(), cmd.getSourceId()) != null) {
            throw exception(STOCK_BATCH_SOURCE_EXISTS, cmd.getSourceType(), cmd.getSourceId());
        }
        Set<String> itemKeys = new TreeSet<>();
        for (ErpStockPostItem item : items) {
            String key = item.getItemSource() + "|" + item.getItemId();
            if (!itemKeys.add(key)) {
                throw exception(STOCK_BATCH_ITEM_DUPLICATE, item.getItemId());
            }
        }
        // 2. 批次头
        String batchNo = cmd.getBatchNo() != null && !cmd.getBatchNo().isBlank()
                ? cmd.getBatchNo() : noRedisDAO.generateBatchNo(cmd.getOwnerType());
        if (batchMapper.selectByBatchNo(batchNo) != null) {
            throw exception(STOCK_BATCH_NUMBER_GENERATE_FAIL);
        }
        BigDecimal totalAmount = items.stream().map(item -> nullToZero(item.getAmountTaxIncl()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        ErpStockBatchDO batch = ErpStockBatchDO.builder()
                .batchNo(batchNo)
                .projectId(cmd.getProjectId())
                .warehouseId(cmd.getWarehouseId())
                .ownerType(cmd.getOwnerType())
                .sourceType(cmd.getSourceType())
                .sourceId(cmd.getSourceId())
                .sourceNo(cmd.getSourceNo())
                .arrivalDate(cmd.getArrivalDate() != null ? cmd.getArrivalDate() : LocalDate.now())
                .truckNo(cmd.getTruckNo())
                .status(20)
                .totalAmountTaxIncl(normalizeAmount(totalAmount))
                .costBasis(cmd.getCostBasis())
                .remark(cmd.getBatchRemark())
                .build();
        batchMapper.insert(batch);

        // 3. 逐行建批次明细、更新库存、写流水
        for (ErpStockPostItem item : items) {
            BigDecimal quantity = normalizeQuantity(item.getQuantity());
            ErpStockBatchItemDO batchItem = ErpStockBatchItemDO.builder()
                    .batchId(batch.getId())
                    .itemSource(item.getItemSource())
                    .itemId(item.getItemId())
                    .boqItemId(item.getBoqItemId())
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .unit(item.getUnit())
                    .sourceItemId(item.getSourceItemId())
                    .inCount(quantity)
                    .remainCount(quantity)
                    .unitPrice(nullToZero(item.getUnitCostTaxIncl()))
                    .unitCostTaxIncl(normalizeAmount(item.getUnitCostTaxIncl()))
                    .amountTaxIncl(normalizeAmount(item.getAmountTaxIncl()))
                    .build();
            batchItemMapper.insert(batchItem);

            ErpStockDO stock = stockMap.get(buildStockKey(
                    item.getItemSource(), item.getItemId(), cmd.getOwnerType()));
            BigDecimal totalCount = updateStockCount(stock, quantity);
            insertRecord(cmd, item, batch, batchItem, quantity, totalCount,
                    item.getUnitCostTaxIncl(), item.getAmountTaxIncl());
        }
    }

    private void postOutbound(ErpStockPostCmd cmd, List<ErpStockPostItem> items,
                              Map<String, ErpStockDO> stockMap) {
        Map<Long, ErpStockBatchDO> batchCache = new LinkedHashMap<>();
        for (ErpStockPostItem item : items) {
            BigDecimal remaining = normalizeQuantity(item.getQuantity());
            List<ErpStockBatchItemDO> allocations = resolveOutboundAllocations(
                    cmd.getProjectId(), cmd.getWarehouseId(), cmd.getOwnerType(), item, remaining);
            ErpStockDO stock = stockMap.get(buildStockKey(
                    item.getItemSource(), item.getItemId(), cmd.getOwnerType()));
            for (ErpStockBatchItemDO batchItem : allocations) {
                BigDecimal take = normalizeQuantity(batchItem.getRemainCount());
                ErpStockBatchDO batch = batchCache.computeIfAbsent(batchItem.getBatchId(),
                        id -> batchMapper.selectById(id));
                if (batch == null || !Objects.equals(batch.getStatus(), 20)) {
                    throw exception(STOCK_BATCH_STATUS_INVALID, batchItem.getBatchId());
                }
                // 条件扣减批次余量
                int updated = batchItemMapper.update(null, new LambdaUpdateWrapper<ErpStockBatchItemDO>()
                        .eq(ErpStockBatchItemDO::getId, batchItem.getId())
                        .ge(ErpStockBatchItemDO::getRemainCount, take)
                        .setSql("remain_count = remain_count - " + take.toPlainString()));
                if (updated == 0) {
                    throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, item.getItemId(),
                            cmd.getOwnerType(), batchItem.getId(), take, batchItem.getRemainCount());
                }
                BigDecimal totalCount = updateStockCount(stock, take.negate());
                BigDecimal unitCost = nullToZero(batchItem.getUnitCostTaxIncl());
                insertRecord(cmd, item, batch, batchItem, take.negate(), totalCount,
                        unitCost, normalizeAmount(take.multiply(unitCost)));
            }
        }
    }

    /**
     * 返回本次扣减的批次明细（每个 batchItem 的 remainCount 字段被临时设置为“本次扣减量”）。
     */
    private List<ErpStockBatchItemDO> resolveOutboundAllocations(Long projectId, Long warehouseId,
                                                                 String ownerType, ErpStockPostItem item,
                                                                 BigDecimal remaining) {
        List<ErpStockBatchItemDO> result = new ArrayList<>();
        if (item.getBatchItemId() != null) {
            ErpStockBatchItemDO batchItem = batchItemMapper.selectOneForUpdate(
                    ErpStockBatchItemDO::getId, item.getBatchItemId());
            if (batchItem == null || !isSameBatchItemKey(batchItem, item.getItemSource(), item.getItemId())
                    || nullToZero(batchItem.getRemainCount()).compareTo(remaining) < 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, item.getItemId(),
                        ownerType, item.getBatchItemId(), remaining,
                        batchItem != null ? batchItem.getRemainCount() : BigDecimal.ZERO);
            }
            ErpStockBatchItemDO allocation = new ErpStockBatchItemDO();
            allocation.setId(batchItem.getId());
            allocation.setBatchId(batchItem.getBatchId());
            allocation.setItemSource(batchItem.getItemSource());
            allocation.setItemId(batchItem.getItemId());
            allocation.setBoqItemId(batchItem.getBoqItemId());
            allocation.setUnit(batchItem.getUnit());
            allocation.setUnitCostTaxIncl(batchItem.getUnitCostTaxIncl());
            allocation.setRemainCount(remaining);
            result.add(allocation);
            return result;
        }
        List<ErpStockBatchItemDO> candidates = batchItemMapper.selectAvailableForUpdate(
                projectId, warehouseId, ownerType, item.getItemSource(), item.getItemId());
        BigDecimal available = candidates.stream().map(c -> nullToZero(c.getRemainCount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(remaining) < 0) {
            throw exception(MEASUREMENT_CONSUMPTION_STOCK_SHORTAGE, item.getItemCode(),
                    ownerType, remaining, available);
        }
        BigDecimal need = remaining;
        for (ErpStockBatchItemDO candidate : candidates) {
            if (need.signum() <= 0) {
                break;
            }
            BigDecimal take = candidate.getRemainCount().min(need);
            ErpStockBatchItemDO allocation = new ErpStockBatchItemDO();
            allocation.setId(candidate.getId());
            allocation.setBatchId(candidate.getBatchId());
            allocation.setItemSource(candidate.getItemSource());
            allocation.setItemId(candidate.getItemId());
            allocation.setBoqItemId(candidate.getBoqItemId());
            allocation.setUnit(candidate.getUnit());
            allocation.setUnitCostTaxIncl(candidate.getUnitCostTaxIncl());
            allocation.setRemainCount(take);
            result.add(allocation);
            need = need.subtract(take);
        }
        if (need.signum() > 0) {
            throw exception(MEASUREMENT_CONSUMPTION_STOCK_SHORTAGE, item.getItemCode(),
                    ownerType, remaining, available);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverse(ErpStockReverseCmd cmd) {
        if (cmd.getOriginalBizType() == null || cmd.getReverseBizType() == null
                || cmd.getSourceId() == null || cmd.getPostingVersion() == null) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
        }
        // 幂等：已反冲则直接返回
        if (CollUtil.isNotEmpty(stockRecordMapper.selectListForReverse(
                cmd.getReverseBizType(), cmd.getSourceId(), cmd.getPostingVersion()))) {
            return;
        }
        List<ErpStockRecordDO> originalRecords = stockRecordMapper.selectListForReverse(
                cmd.getOriginalBizType(), cmd.getSourceId(), cmd.getPostingVersion());
        if (CollUtil.isEmpty(originalRecords)) {
            throw exception(STOCK_LEDGER_REVERSE_NOT_FOUND, cmd.getSourceType(),
                    cmd.getSourceId(), cmd.getPostingVersion());
        }
        Long batchIdToClose = null;
        for (ErpStockRecordDO record : originalRecords) {
            ErpStockBatchItemDO batchItem = batchItemMapper.selectOneForUpdate(
                    ErpStockBatchItemDO::getId, record.getBatchItemId());
            if (batchItem == null) {
                throw exception(STOCK_BATCH_NOT_EXISTS, record.getBatchItemId());
            }
            String itemSource = resolveItemSource(record.getItemSource(), record.getOwnerType());
            Long itemId = resolveItemId(record.getItemId(), record.getBoqItemId());
            ErpStockDO stock = stockMapper.selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(
                    itemSource, itemId, record.getWarehouseId(), record.getOwnerType());
            if (stock == null) {
                throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
            }
            // 原始 count 为正（入库）时反冲减回；为负（出库）时反冲加回
            BigDecimal delta = normalizeQuantity(record.getCount().negate());
            BigDecimal newRemain = normalizeQuantity(nullToZero(batchItem.getRemainCount())
                    .subtract(record.getCount()));
            if (newRemain.signum() < 0 || newRemain.compareTo(nullToZero(batchItem.getInCount())) > 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, itemId,
                        record.getOwnerType(), batchItem.getId(), record.getCount(),
                        batchItem.getRemainCount());
            }
            batchItemMapper.updateById(new ErpStockBatchItemDO().setId(batchItem.getId())
                    .setRemainCount(newRemain));
            BigDecimal totalCount = updateStockCount(stock, delta);
            ErpStockBatchDO batch = batchMapper.selectById(record.getBatchId());
            insertReverseRecord(cmd, record, batch, totalCount, delta);
            if (Objects.equals(cmd.getSourceType(), ErpStockSourceTypeEnum.PURCHASE_IN.getType())
                    || Objects.equals(cmd.getSourceType(), ErpStockSourceTypeEnum.OWNER_SUPPLIED.getType())) {
                batchIdToClose = record.getBatchId();
            }
        }
        // 入库反审核：入库数量全部回补（remain_count 归零）后置作废，释放来源唯一索引
        if (batchIdToClose != null) {
            List<ErpStockBatchItemDO> batchItems = batchItemMapper.selectListByBatchId(batchIdToClose);
            boolean allRestored = batchItems.stream().allMatch(item ->
                    nullToZero(item.getRemainCount()).signum() == 0);
            if (allRestored) {
                batchMapper.updateById(new ErpStockBatchDO().setId(batchIdToClose).setStatus(40));
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void correctConsumption(ErpStockConsumptionCorrectCmd cmd) {
        validateCorrectionCmd(cmd);
        BigDecimal oldQuantity = normalizeQuantity(cmd.getOldQuantity());
        BigDecimal newQuantity = normalizeQuantity(cmd.getNewQuantity());
        BigDecimal delta = normalizeQuantity(newQuantity.subtract(oldQuantity));
        if (delta.signum() == 0) {
            return;
        }
        // 1. 锁定聚合投影
        stockMapper.insertStockIfAbsent(cmd.getItemSource(), cmd.getItemId(), cmd.getBoqItemId(),
                cmd.getProjectId(), cmd.getOwnerType(), cmd.getWarehouseId());
        ErpStockDO stock = stockMapper.selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(
                cmd.getItemSource(), cmd.getItemId(), cmd.getWarehouseId(), cmd.getOwnerType());
        if (stock == null) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
        }
        // 2. 差额补扣或退回
        if (delta.signum() > 0) {
            correctOutbound(cmd, stock, delta);
        } else {
            correctInbound(cmd, stock, delta.negate());
        }
    }

    private void correctOutbound(ErpStockConsumptionCorrectCmd cmd, ErpStockDO stock,
                                 BigDecimal quantity) {
        ErpStockPostItem item = ErpStockPostItem.builder()
                .itemSource(cmd.getItemSource())
                .itemId(cmd.getItemId())
                .boqItemId(cmd.getBoqItemId())
                .sourceItemId(cmd.getConsumptionId())
                .quantity(quantity)
                .unit(cmd.getUnit())
                .batchItemId(cmd.getBatchItemId())
                .itemCode(cmd.getItemCode())
                .itemName(cmd.getItemName())
                .build();
        List<ErpStockBatchItemDO> allocations = resolveOutboundAllocations(cmd.getProjectId(),
                cmd.getWarehouseId(), cmd.getOwnerType(), item, quantity);
        for (ErpStockBatchItemDO allocation : allocations) {
            BigDecimal take = normalizeQuantity(allocation.getRemainCount());
            ErpStockBatchDO batch = batchMapper.selectById(allocation.getBatchId());
            if (batch == null || !Objects.equals(batch.getStatus(), 20)) {
                throw exception(STOCK_BATCH_STATUS_INVALID, allocation.getBatchId());
            }
            int updated = batchItemMapper.update(null, new LambdaUpdateWrapper<ErpStockBatchItemDO>()
                    .eq(ErpStockBatchItemDO::getId, allocation.getId())
                    .ge(ErpStockBatchItemDO::getRemainCount, take)
                    .setSql("remain_count = remain_count - " + take.toPlainString()));
            if (updated == 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, cmd.getItemId(),
                        cmd.getOwnerType(), allocation.getId(), take,
                        allocation.getRemainCount());
            }
            BigDecimal totalCount = updateStockCount(stock, take.negate());
            BigDecimal unitCost = nullToZero(allocation.getUnitCostTaxIncl());
            insertCorrectionRecord(cmd, batch, allocation, take.negate(), totalCount, unitCost);
        }
    }

    /**
     * 减少消耗：只退回该消耗行历史上实际扣减过的批次（按最近扣减优先），
     * 不新建批次，也不动其他单据的批次分配。
     */
    private void correctInbound(ErpStockConsumptionCorrectCmd cmd, ErpStockDO stock,
                                BigDecimal quantity) {
        List<ErpStockRecordDO> records = stockRecordMapper.selectListByBizItem(
                cmd.getSourceId(), cmd.getConsumptionId());
        // 净消耗按批次汇总，最近扣减的批次排在前面
        Map<Long, BigDecimal> netByBatch = new LinkedHashMap<>();
        for (int i = records.size() - 1; i >= 0; i--) {
            ErpStockRecordDO record = records.get(i);
            netByBatch.merge(record.getBatchItemId(), record.getCount().negate(), BigDecimal::add);
        }
        BigDecimal remaining = normalizeQuantity(quantity);
        for (Map.Entry<Long, BigDecimal> entry : netByBatch.entrySet()) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal available = normalizeQuantity(entry.getValue());
            if (available.signum() <= 0) {
                continue;
            }
            ErpStockBatchItemDO batchItem = batchItemMapper.selectOneForUpdate(
                    ErpStockBatchItemDO::getId, entry.getKey());
            if (batchItem == null || !isSameBatchItemKey(batchItem, cmd.getItemSource(), cmd.getItemId())) {
                throw exception(STOCK_BATCH_NOT_EXISTS, entry.getKey());
            }
            BigDecimal take = available.min(remaining);
            BigDecimal newRemain = normalizeQuantity(nullToZero(batchItem.getRemainCount()).add(take));
            if (newRemain.compareTo(nullToZero(batchItem.getInCount())) > 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, cmd.getItemId(),
                        cmd.getOwnerType(), batchItem.getId(), take, batchItem.getRemainCount());
            }
            batchItemMapper.updateById(new ErpStockBatchItemDO().setId(batchItem.getId())
                    .setRemainCount(newRemain));
            BigDecimal totalCount = updateStockCount(stock, take);
            ErpStockBatchDO batch = batchMapper.selectById(batchItem.getBatchId());
            insertCorrectionRecord(cmd, batch, batchItem, take, totalCount,
                    nullToZero(batchItem.getUnitCostTaxIncl()));
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw exception(MEASUREMENT_CONSUMPTION_REVERSE_FAIL, cmd.getSourceId());
        }
    }

    private void insertCorrectionRecord(ErpStockConsumptionCorrectCmd cmd, ErpStockBatchDO batch,
                                        ErpStockBatchItemDO batchItem, BigDecimal count,
                                        BigDecimal totalCount, BigDecimal unitCost) {
        stockRecordMapper.insert(ErpStockRecordDO.builder()
                .itemSource(cmd.getItemSource())
                .itemId(cmd.getItemId())
                .boqItemId(cmd.getBoqItemId())
                .itemCode(cmd.getItemCode())
                .itemName(cmd.getItemName())
                .projectId(cmd.getProjectId())
                .ownerType(cmd.getOwnerType())
                .warehouseId(cmd.getWarehouseId())
                .batchId(batch.getId())
                .batchItemId(batchItem.getId())
                .batchNo(batch.getBatchNo())
                .sourceType(cmd.getSourceType())
                .bizType(ErpStockRecordBizTypeEnum.CONSUME_CORRECTION.getType())
                .bizId(cmd.getSourceId())
                .bizItemId(cmd.getConsumptionId())
                .bizNo(cmd.getSourceNo())
                .bizTime(cmd.getBizTime())
                .postingVersion(cmd.getPostingVersion())
                .count(normalizeQuantity(count))
                .totalCount(normalizeQuantity(totalCount))
                .unit(cmd.getUnit())
                .unitCostTaxIncl(normalizeAmount(unitCost))
                .amountTaxIncl(normalizeAmount(count.multiply(unitCost)))
                .build());
    }

    private void validateCorrectionCmd(ErpStockConsumptionCorrectCmd cmd) {
        if (cmd == null || cmd.getSourceType() == null || cmd.getSourceId() == null
                || cmd.getSourceNo() == null || cmd.getConsumptionId() == null
                || cmd.getProjectId() == null || cmd.getWarehouseId() == null
                || cmd.getOwnerType() == null
                || cmd.getOldQuantity() == null || cmd.getNewQuantity() == null
                || cmd.getNewQuantity().signum() < 0 || cmd.getPostingVersion() == null) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID,
                    cmd != null ? cmd.getSourceType() : null, cmd != null ? cmd.getSourceId() : null);
        }
        String itemSource = resolveItemSource(cmd.getItemSource(), cmd.getOwnerType());
        Long itemId = resolveItemId(cmd.getItemId(), cmd.getBoqItemId());
        if (itemId == null || !ErpStockItemSourceEnum.isValid(itemSource)) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
        }
        cmd.setItemSource(itemSource);
        cmd.setItemId(itemId);
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(
                cmd.getProjectId(), cmd.getWarehouseId()) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, cmd.getWarehouseId(), cmd.getProjectId());
        }
        ResolvedLedgerItem resolved = resolveLedgerItem(itemSource, itemId, cmd.getProjectId(),
                null, cmd.getOwnerType(), cmd.getSourceType());
        if (cmd.getBoqItemId() == null) {
            cmd.setBoqItemId(resolved.boqItemId);
        }
        String unit = cmd.getUnit() != null ? cmd.getUnit() : resolved.unit;
        if (!Objects.equals(unit, resolved.unit)) {
            throw exception(STOCK_LEDGER_UNIT_MISMATCH, itemId, unit, resolved.unit);
        }
        cmd.setUnit(unit);
        if (cmd.getItemCode() == null) {
            cmd.setItemCode(resolved.code);
        }
        if (cmd.getItemName() == null) {
            cmd.setItemName(resolved.name);
        }
        if (cmd.getBizTime() == null) {
            cmd.setBizTime(LocalDateTime.now());
        }
    }

    @Override
    public BigDecimal getAvailable(Long projectId, Long warehouseId, String ownerType,
                                   String itemSource, Long itemId) {
        if (itemId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = batchItemMapper.selectSumRemainByItem(
                projectId, warehouseId, ownerType, resolveItemSource(itemSource, ownerType), itemId);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    @Override
    public PageResult<ErpStockDO> getProjectStockPage(ErpProjectStockPageReqVO reqVO) {
        applyItemFilter(reqVO);
        return stockMapper.selectProjectPage(reqVO);
    }

    @Override
    public ErpStockSummaryRespVO getStockSummary(ErpProjectStockPageReqVO reqVO) {
        // 构造独立查询条件，避免修改入参对象，并支持不选项目时的全项目汇总
        ErpProjectStockPageReqVO query = new ErpProjectStockPageReqVO();
        if (reqVO != null) {
            query.setProjectId(reqVO.getProjectId());
            query.setWarehouseId(reqVO.getWarehouseId());
            query.setItemSource(reqVO.getItemSource());
            query.setItemId(reqVO.getItemId());
            query.setBoqItemId(reqVO.getBoqItemId());
            query.setOwnerType(reqVO.getOwnerType());
            query.setMaterialSource(reqVO.getMaterialSource());
            query.setKeyword(reqVO.getKeyword());
        }
        query.setOnlyPositive(true);
        applyItemFilter(query);
        ErpStockSummaryRespVO summary = new ErpStockSummaryRespVO();
        List<ErpStockDO> rows = stockMapper.selectProjectList(query);
        if (CollUtil.isEmpty(rows)) {
            return summary;
        }
        Set<String> aMaterialKeys = new java.util.HashSet<>();
        Set<String> bMaterialKeys = new java.util.HashSet<>();
        BigDecimal bValuation = BigDecimal.ZERO;
        for (ErpStockDO row : rows) {
            Long itemId = resolveItemId(row.getItemId(), row.getBoqItemId());
            if (itemId == null || row.getCount() == null || row.getCount().signum() <= 0) {
                continue;
            }
            String itemSource = resolveItemSource(row.getItemSource(), row.getOwnerType());
            String materialKey = itemSource + "|" + itemId;
            if (OWNER_TYPE_A.equals(row.getOwnerType())) {
                aMaterialKeys.add(materialKey);
            } else if ("B".equals(row.getOwnerType())) {
                bMaterialKeys.add(materialKey);
                bValuation = bValuation.add(nullToZero(batchItemMapper.selectSumRemainValuation(
                        row.getProjectId(), row.getWarehouseId(), row.getOwnerType(),
                        itemSource, itemId)));
            }
        }
        summary.setAMaterialCount((long) aMaterialKeys.size());
        summary.setBMaterialCount((long) bMaterialKeys.size());
        summary.setBValuationAmount(normalizeAmount(bValuation));
        return summary;
    }

    @Override
    public ErpProjectStockMetricsRespVO getProjectStockMetrics(Long projectId, Long warehouseId,
                                                               String ownerType, String itemSource,
                                                               Long itemId) {
        String effectiveSource = resolveItemSource(itemSource, ownerType);
        ErpProjectStockMetricsRespVO metrics = new ErpProjectStockMetricsRespVO();
        ErpStockRecordAggregateDO aggregate = stockRecordMapper.selectAggregate(
                projectId, warehouseId, ownerType, effectiveSource, itemId);
        if (aggregate != null) {
            metrics.setTotalInCount(normalizeQuantity(aggregate.getTotalInCount()));
            metrics.setTotalReturnCount(normalizeQuantity(aggregate.getTotalReturnCount()));
            metrics.setTotalConsumeCount(normalizeQuantity(aggregate.getTotalConsumeCount()));
        }
        if ("B".equals(ownerType)) {
            metrics.setValuationAmount(normalizeAmount(batchItemMapper.selectSumRemainValuation(
                    projectId, warehouseId, ownerType, effectiveSource, itemId)));
        }
        return metrics;
    }

    /**
     * 关键字/物料来源转为 (item_source, item_id) 主键集合；无筛选条件时不限制。
     */
    private void applyItemFilter(ErpProjectStockPageReqVO reqVO) {
        if (reqVO == null) {
            return;
        }
        if (StrUtil.isBlank(reqVO.getItemSource()) && StrUtil.isNotBlank(reqVO.getMaterialSource())) {
            if ("PURCHASE".equals(reqVO.getMaterialSource())) {
                reqVO.setItemSource(ErpStockItemSourceEnum.CATALOG.getSource());
            } else if ("CONTRACT".equals(reqVO.getMaterialSource())
                    || "OWNER_EXTRA".equals(reqVO.getMaterialSource())) {
                reqVO.setItemSource(ErpStockItemSourceEnum.PRICING.getSource());
            }
        }
        boolean hasKeyword = reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank();
        if (!hasKeyword) {
            reqVO.setPricingItemIds(null);
            reqVO.setCatalogIds(null);
            return;
        }
        String itemSource = reqVO.getItemSource();
        if (StrUtil.isBlank(itemSource) || ErpStockItemSourceEnum.PRICING.getSource().equals(itemSource)) {
            List<ErpPricingItemDO> pricingItems = pricingItemMapper != null
                    ? pricingItemMapper.selectListByProjectKeyword(reqVO.getProjectId(), reqVO.getKeyword())
                    : Collections.emptyList();
            List<Long> ids = pricingItems.stream().map(ErpPricingItemDO::getId).toList();
            reqVO.setPricingItemIds(ids.isEmpty() ? List.of(-1L) : ids);
        } else {
            reqVO.setPricingItemIds(null);
        }
        if (StrUtil.isBlank(itemSource) || ErpStockItemSourceEnum.CATALOG.getSource().equals(itemSource)) {
            List<ErpPurchaseCatalogDO> catalogs = purchaseCatalogMapper != null
                    ? purchaseCatalogMapper.selectListByKeyword(reqVO.getKeyword())
                    : Collections.emptyList();
            List<Long> ids = catalogs.stream().map(ErpPurchaseCatalogDO::getId).toList();
            reqVO.setCatalogIds(ids.isEmpty() ? List.of(-1L) : ids);
        } else {
            reqVO.setCatalogIds(null);
        }
    }

    @Override
    public PageResult<ErpStockBatchDO> getBatchPage(ErpStockBatchPageReqVO reqVO) {
        return batchMapper.selectPage(reqVO);
    }

    @Override
    public ErpStockBatchDO getBatch(Long id) {
        return batchMapper.selectById(id);
    }

    @Override
    public List<ErpStockBatchItemDO> getBatchItemList(Long batchId) {
        return batchItemMapper.selectListByBatchId(batchId);
    }

    @Override
    public List<ErpStockBatchItemDO> getBatchItemList(Collection<Long> batchIds) {
        return CollUtil.isEmpty(batchIds) ? Collections.emptyList()
                : batchItemMapper.selectListByBatchIds(batchIds);
    }

    @Override
    public PageResult<ErpEngineeringConsumptionDO> getConsumptionPage(ErpConsumptionPageReqVO reqVO) {
        return consumptionMapper.selectPage(reqVO);
    }

    @Override
    public PageResult<ErpStockRecordDO> getRecordPage(ErpStockLedgerRecordPageReqVO reqVO) {
        return stockRecordMapper.selectLedgerPage(reqVO);
    }

    private void validatePostCmd(ErpStockPostCmd cmd) {
        if (cmd == null || cmd.getDirection() == null
                || (!DIRECTION_IN.equals(cmd.getDirection()) && !DIRECTION_OUT.equals(cmd.getDirection()))) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID, null, null);
        }
        if (cmd.getSourceType() == null || cmd.getSourceId() == null || cmd.getSourceNo() == null
                || cmd.getBizType() == null || cmd.getProjectId() == null
                || cmd.getWarehouseId() == null || cmd.getOwnerType() == null) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(
                cmd.getProjectId(), cmd.getWarehouseId()) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, cmd.getWarehouseId(), cmd.getProjectId());
        }
        if (CollUtil.isEmpty(cmd.getItems())) {
            throw exception(STOCK_LEDGER_SOURCE_ITEM_INVALID, null);
        }
        Long contractId = cmd.getContractId() != null ? cmd.getContractId() : 0L;
        for (ErpStockPostItem item : cmd.getItems()) {
            String itemSource = resolveItemSource(item.getItemSource(), cmd.getOwnerType());
            Long itemId = resolveItemId(item.getItemId(), item.getBoqItemId());
            if (itemId == null || !ErpStockItemSourceEnum.isValid(itemSource)
                    || item.getSourceItemId() == null
                    || item.getQuantity() == null || item.getQuantity().signum() <= 0) {
                throw exception(STOCK_LEDGER_SOURCE_ITEM_INVALID, item.getSourceItemId());
            }
            item.setItemSource(itemSource);
            item.setItemId(itemId);
            ResolvedLedgerItem resolved = resolveLedgerItem(itemSource, itemId, cmd.getProjectId(),
                    contractId > 0 ? contractId : null, cmd.getOwnerType(), cmd.getSourceType());
            if (item.getBoqItemId() == null) {
                item.setBoqItemId(resolved.boqItemId);
            }
            String unit = item.getUnit() != null ? item.getUnit() : resolved.unit;
            if (!Objects.equals(unit, resolved.unit)) {
                throw exception(STOCK_LEDGER_UNIT_MISMATCH, itemId, unit, resolved.unit);
            }
            item.setUnit(unit);
            if (item.getItemCode() == null) {
                item.setItemCode(resolved.code);
            }
            if (item.getItemName() == null) {
                item.setItemName(resolved.name);
            }
            if (item.getSpec() == null) {
                item.setSpec(resolved.spec);
            }
        }
        cmd.setPostingVersion(cmd.getPostingVersion() != null ? cmd.getPostingVersion() : 0);
        cmd.setBizTime(cmd.getBizTime() != null ? cmd.getBizTime() : LocalDateTime.now());
    }

    private ResolvedLedgerItem resolveLedgerItem(String itemSource, Long itemId, Long projectId,
                                                 Long contractId, String ownerType, String sourceType) {
        if (ErpStockItemSourceEnum.PRICING.getSource().equals(itemSource)) {
            ErpPricingItemDO pricingItem = pricingItemService.validatePricingItemUsable(
                    itemId, projectId, contractId);
            return new ResolvedLedgerItem(pricingItem.getCode(), pricingItem.getName(),
                    ErpPricingItemService.buildSnapshotSpec(pricingItem), pricingItem.getUnit(),
                    pricingItem.getBoqItemId());
        }
        if (ErpStockItemSourceEnum.CATALOG.getSource().equals(itemSource)) {
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.validatePurchaseCatalogUsable(itemId);
            return new ResolvedLedgerItem(catalog.getCode(), catalog.getName(),
                    StrUtil.nullToEmpty(catalog.getSpec()), catalog.getUnit(), null);
        }
        // BOQ_LEGACY 历史库存反冲/兼容路径
        ErpBoqItemDO boqItem;
        if (isProjectConsumptionSource(sourceType)) {
            boqItem = boqItemService.validateStockConsumptionItem(itemId, projectId, ownerType);
        } else if (isOwnerSuppliedSource(sourceType) && OWNER_TYPE_A.equals(ownerType)) {
            boqItem = boqItemService.validateStockItemForOwnerA(itemId, projectId);
        } else {
            boqItem = boqItemService.validateStockItemForPurchaseB(
                    itemId, projectId, contractId != null ? contractId : 0L);
        }
        return new ResolvedLedgerItem(boqItem.getItemCode(), boqItem.getItemName(),
                StrUtil.nullToEmpty(boqItem.getSpec()), boqItemService.resolveEffectiveStockUnit(boqItem),
                boqItem.getId());
    }

    private record ResolvedLedgerItem(String code, String name, String spec, String unit, Long boqItemId) {
    }

    private static String resolveItemSource(String itemSource, String ownerType) {
        return StrUtil.isNotBlank(itemSource)
                ? itemSource
                : ErpStockItemSourceEnum.resolveByOwnerType(ownerType);
    }

    private static Long resolveItemId(Long itemId, Long boqItemId) {
        return itemId != null ? itemId : boqItemId;
    }

    private static String buildStockKey(String itemSource, Long itemId, String ownerType) {
        return itemSource + "|" + itemId + "|" + ownerType;
    }

    private static boolean isSameBatchItemKey(ErpStockBatchItemDO batchItem, String itemSource, Long itemId) {
        if (Objects.equals(batchItem.getItemSource(), itemSource)
                && Objects.equals(batchItem.getItemId(), itemId)) {
            return true;
        }
        return batchItem.getItemSource() == null && Objects.equals(batchItem.getBoqItemId(), itemId);
    }

    private static boolean isProjectConsumptionSource(String sourceType) {
        return ErpStockSourceTypeEnum.MEASUREMENT.getType().equals(sourceType)
                || ErpStockSourceTypeEnum.PROGRESS.getType().equals(sourceType);
    }

    private static boolean isOwnerSuppliedSource(String sourceType) {
        return ErpStockSourceTypeEnum.OWNER_SUPPLIED.getType().equals(sourceType)
                || ErpStockSourceTypeEnum.OWNER_RETURN.getType().equals(sourceType);
    }

    private BigDecimal updateStockCount(ErpStockDO stock, BigDecimal delta) {
        if (delta.signum() == 0) {
            return normalizeQuantity(stock.getCount());
        }
        int updated = stockMapper.updateCountIncrement(stock.getId(), delta, false);
        if (updated == 0) {
            throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, resolveItemId(stock.getItemId(), stock.getBoqItemId()),
                    stock.getOwnerType(), stock.getId(), delta.abs(), stock.getCount());
        }
        BigDecimal total = normalizeQuantity(stock.getCount().add(delta));
        stock.setCount(total);
        return total;
    }

    private void insertRecord(ErpStockPostCmd cmd, ErpStockPostItem item, ErpStockBatchDO batch,
                              ErpStockBatchItemDO batchItem, BigDecimal count, BigDecimal totalCount,
                              BigDecimal unitCost, BigDecimal amount) {
        stockRecordMapper.insert(ErpStockRecordDO.builder()
                .itemSource(item.getItemSource())
                .itemId(item.getItemId())
                .boqItemId(item.getBoqItemId())
                .itemCode(item.getItemCode())
                .itemName(item.getItemName())
                .projectId(cmd.getProjectId())
                .ownerType(cmd.getOwnerType())
                .warehouseId(cmd.getWarehouseId())
                .batchId(batch.getId())
                .batchItemId(batchItem.getId())
                .batchNo(batch.getBatchNo())
                .sourceType(cmd.getSourceType())
                .bizType(cmd.getBizType())
                .bizId(cmd.getSourceId())
                .bizItemId(item.getSourceItemId())
                .bizNo(cmd.getSourceNo())
                .bizTime(cmd.getBizTime())
                .postingVersion(cmd.getPostingVersion())
                .count(normalizeQuantity(count))
                .totalCount(normalizeQuantity(totalCount))
                .unit(item.getUnit())
                .unitCostTaxIncl(normalizeAmount(unitCost))
                .amountTaxIncl(normalizeAmount(amount))
                .build());
    }

    private void insertReverseRecord(ErpStockReverseCmd cmd, ErpStockRecordDO original,
                                     ErpStockBatchDO batch, BigDecimal totalCount, BigDecimal delta) {
        stockRecordMapper.insert(ErpStockRecordDO.builder()
                .itemSource(resolveItemSource(original.getItemSource(), original.getOwnerType()))
                .itemId(resolveItemId(original.getItemId(), original.getBoqItemId()))
                .boqItemId(original.getBoqItemId())
                .itemCode(original.getItemCode())
                .itemName(original.getItemName())
                .projectId(original.getProjectId())
                .ownerType(original.getOwnerType())
                .warehouseId(original.getWarehouseId())
                .batchId(original.getBatchId())
                .batchItemId(original.getBatchItemId())
                .batchNo(original.getBatchNo())
                .sourceType(original.getSourceType())
                .bizType(cmd.getReverseBizType())
                .bizId(cmd.getSourceId())
                .bizItemId(original.getBizItemId())
                .bizNo(cmd.getSourceNo())
                .bizTime(cmd.getBizTime() != null ? cmd.getBizTime() : LocalDateTime.now())
                .postingVersion(cmd.getPostingVersion())
                .count(normalizeQuantity(delta))
                .totalCount(normalizeQuantity(totalCount))
                .unit(original.getUnit())
                .unitCostTaxIncl(original.getUnitCostTaxIncl())
                .amountTaxIncl(normalizeAmount(delta.multiply(
                        nullToZero(original.getUnitCostTaxIncl()))))
                .build());
    }

    private static BigDecimal normalizeQuantity(BigDecimal value) {
        return nullToZero(value).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeAmount(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
