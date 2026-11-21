package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockMetricsRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockBatchPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordAggregateDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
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
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpBoqItemMapper boqItemMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void post(ErpStockPostCmd cmd) {
        validatePostCmd(cmd);
        boolean inbound = DIRECTION_IN.equals(cmd.getDirection());
        List<ErpStockPostItem> items = new ArrayList<>(cmd.getItems());
        items.sort(Comparator.comparing(ErpStockPostItem::getBoqItemId)
                .thenComparing(ErpStockPostItem::getSourceItemId));

        // 1. 按 (boqItem, owner) 升序锁定聚合行；首次并发用 INSERT ON CONFLICT DO NOTHING
        Map<String, ErpStockDO> stockMap = lockStockRows(cmd, items);
        // 2. 入库：一条来源单据一条批次头，明细按 BOQ 行
        if (inbound) {
            postInbound(cmd, items, stockMap);
        } else {
            postOutbound(cmd, items, stockMap);
        }
    }

    private Map<String, ErpStockDO> lockStockRows(ErpStockPostCmd cmd, List<ErpStockPostItem> items) {
        Map<String, ErpStockDO> stockMap = new LinkedHashMap<>();
        Set<String> keys = new TreeSet<>();
        for (ErpStockPostItem item : items) {
            keys.add(item.getBoqItemId() + "|" + cmd.getOwnerType());
        }
        for (String key : keys) {
            String[] parts = key.split("\\|");
            Long boqItemId = Long.valueOf(parts[0]);
            stockMapper.insertBoqStockIfAbsent(boqItemId, cmd.getProjectId(), cmd.getOwnerType(),
                    cmd.getWarehouseId());
            ErpStockDO stock = stockMapper.selectByBoqItemIdAndWarehouseIdAndOwnerTypeForUpdate(
                    boqItemId, cmd.getWarehouseId(), cmd.getOwnerType());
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
        Set<Long> boqIds = new TreeSet<>();
        for (ErpStockPostItem item : items) {
            if (!boqIds.add(item.getBoqItemId())) {
                throw exception(STOCK_BATCH_ITEM_DUPLICATE, item.getBoqItemId());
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
                    .boqItemId(item.getBoqItemId())
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .unit(item.getUnit())
                    .sourceItemId(item.getSourceItemId())
                    .inCount(quantity)
                    .remainCount(quantity)
                    .unitPrice(nullToZero(item.getUnitCostTaxIncl()))
                    .unitCostTaxIncl(normalizeAmount(item.getUnitCostTaxIncl()))
                    .amountTaxIncl(normalizeAmount(item.getAmountTaxIncl()))
                    .build();
            batchItemMapper.insert(batchItem);

            ErpStockDO stock = stockMap.get(item.getBoqItemId() + "|" + cmd.getOwnerType());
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
            ErpStockDO stock = stockMap.get(item.getBoqItemId() + "|" + cmd.getOwnerType());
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
                    throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, item.getBoqItemId(),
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
            if (batchItem == null || !Objects.equals(batchItem.getBoqItemId(), item.getBoqItemId())
                    || nullToZero(batchItem.getRemainCount()).compareTo(remaining) < 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, item.getBoqItemId(),
                        ownerType, item.getBatchItemId(), remaining,
                        batchItem != null ? batchItem.getRemainCount() : BigDecimal.ZERO);
            }
            ErpStockBatchItemDO allocation = new ErpStockBatchItemDO();
            allocation.setId(batchItem.getId());
            allocation.setBatchId(batchItem.getBatchId());
            allocation.setBoqItemId(batchItem.getBoqItemId());
            allocation.setUnit(batchItem.getUnit());
            allocation.setUnitCostTaxIncl(batchItem.getUnitCostTaxIncl());
            allocation.setRemainCount(remaining);
            result.add(allocation);
            return result;
        }
        List<ErpStockBatchItemDO> candidates = batchItemMapper.selectAvailableForUpdate(
                projectId, warehouseId, ownerType, item.getBoqItemId());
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
            ErpStockDO stock = stockMapper.selectByBoqItemIdAndWarehouseIdAndOwnerTypeForUpdate(
                    record.getBoqItemId(), record.getWarehouseId(), record.getOwnerType());
            if (stock == null) {
                throw exception(STOCK_LEDGER_SOURCE_INVALID, cmd.getSourceType(), cmd.getSourceId());
            }
            // 原始 count 为正（入库）时反冲减回；为负（出库）时反冲加回
            BigDecimal delta = normalizeQuantity(record.getCount().negate());
            BigDecimal newRemain = normalizeQuantity(nullToZero(batchItem.getRemainCount())
                    .subtract(record.getCount()));
            if (newRemain.signum() < 0 || newRemain.compareTo(nullToZero(batchItem.getInCount())) > 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, record.getBoqItemId(),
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
        stockMapper.insertBoqStockIfAbsent(cmd.getBoqItemId(), cmd.getProjectId(),
                cmd.getOwnerType(), cmd.getWarehouseId());
        ErpStockDO stock = stockMapper.selectByBoqItemIdAndWarehouseIdAndOwnerTypeForUpdate(
                cmd.getBoqItemId(), cmd.getWarehouseId(), cmd.getOwnerType());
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
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, cmd.getBoqItemId(),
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
            if (batchItem == null || !Objects.equals(batchItem.getBoqItemId(), cmd.getBoqItemId())) {
                throw exception(STOCK_BATCH_NOT_EXISTS, entry.getKey());
            }
            BigDecimal take = available.min(remaining);
            BigDecimal newRemain = normalizeQuantity(nullToZero(batchItem.getRemainCount()).add(take));
            if (newRemain.compareTo(nullToZero(batchItem.getInCount())) > 0) {
                throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, cmd.getBoqItemId(),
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
                .boqItemId(cmd.getBoqItemId())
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
                || cmd.getOwnerType() == null || cmd.getBoqItemId() == null
                || cmd.getOldQuantity() == null || cmd.getNewQuantity() == null
                || cmd.getNewQuantity().signum() < 0 || cmd.getPostingVersion() == null) {
            throw exception(STOCK_LEDGER_SOURCE_INVALID,
                    cmd != null ? cmd.getSourceType() : null, cmd != null ? cmd.getSourceId() : null);
        }
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(
                cmd.getProjectId(), cmd.getWarehouseId()) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, cmd.getWarehouseId(), cmd.getProjectId());
        }
        // 消耗/更正按 ownerType 分流：A 走甲供规则，B 走乙供规则（项目级放宽）
        ErpBoqItemDO boqItem = boqItemService.validateStockConsumptionItem(
                cmd.getBoqItemId(), cmd.getProjectId(), cmd.getOwnerType());
        // WORK 项无 stock_unit 时回退 unit，禁止直接读 getStockUnit()
        String stockUnit = boqItemService.resolveEffectiveStockUnit(boqItem);
        String unit = cmd.getUnit() != null ? cmd.getUnit() : stockUnit;
        if (!Objects.equals(unit, stockUnit)) {
            throw exception(STOCK_LEDGER_UNIT_MISMATCH, cmd.getBoqItemId(), unit, stockUnit);
        }
        cmd.setUnit(unit);
        if (cmd.getItemCode() == null) {
            cmd.setItemCode(boqItem.getItemCode());
        }
        if (cmd.getItemName() == null) {
            cmd.setItemName(boqItem.getItemName());
        }
        if (cmd.getBizTime() == null) {
            cmd.setBizTime(LocalDateTime.now());
        }
    }

    @Override
    public BigDecimal getAvailable(Long projectId, Long warehouseId, String ownerType, Long boqItemId) {
        BigDecimal sum = batchItemMapper.selectSumRemainByBoq(projectId, warehouseId, ownerType, boqItemId);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    @Override
    public PageResult<ErpStockDO> getProjectStockPage(ErpProjectStockPageReqVO reqVO) {
        applyBoqItemFilter(reqVO);
        return stockMapper.selectProjectPage(reqVO);
    }

    @Override
    public ErpStockSummaryRespVO getStockSummary(ErpProjectStockPageReqVO reqVO) {
        applyBoqItemFilter(reqVO);
        ErpStockSummaryRespVO summary = new ErpStockSummaryRespVO();
        if (reqVO.getProjectId() == null) {
            return summary;
        }
        reqVO.setOnlyPositive(true);
        List<ErpStockDO> rows = stockMapper.selectProjectList(reqVO);
        Set<Long> aMaterialIds = new java.util.HashSet<>();
        Set<Long> bMaterialIds = new java.util.HashSet<>();
        BigDecimal bValuation = BigDecimal.ZERO;
        for (ErpStockDO row : rows) {
            if (row.getBoqItemId() == null || row.getCount() == null
                    || row.getCount().signum() <= 0) {
                continue;
            }
            if (OWNER_TYPE_A.equals(row.getOwnerType())) {
                aMaterialIds.add(row.getBoqItemId());
            } else if ("B".equals(row.getOwnerType())) {
                bMaterialIds.add(row.getBoqItemId());
                bValuation = bValuation.add(nullToZero(batchItemMapper.selectSumRemainValuation(
                        row.getProjectId(), row.getWarehouseId(), row.getOwnerType(),
                        row.getBoqItemId())));
            }
        }
        summary.setAMaterialCount((long) aMaterialIds.size());
        summary.setBMaterialCount((long) bMaterialIds.size());
        summary.setBValuationAmount(normalizeAmount(bValuation));
        return summary;
    }

    @Override
    public ErpProjectStockMetricsRespVO getProjectStockMetrics(Long projectId, Long warehouseId,
                                                               String ownerType, Long boqItemId) {
        ErpProjectStockMetricsRespVO metrics = new ErpProjectStockMetricsRespVO();
        ErpStockRecordAggregateDO aggregate = stockRecordMapper.selectAggregate(
                projectId, warehouseId, ownerType, boqItemId);
        if (aggregate != null) {
            metrics.setTotalInCount(normalizeQuantity(aggregate.getTotalInCount()));
            metrics.setTotalReturnCount(normalizeQuantity(aggregate.getTotalReturnCount()));
            metrics.setTotalConsumeCount(normalizeQuantity(aggregate.getTotalConsumeCount()));
        }
        if ("B".equals(ownerType)) {
            metrics.setValuationAmount(normalizeAmount(batchItemMapper.selectSumRemainValuation(
                    projectId, warehouseId, ownerType, boqItemId)));
        }
        return metrics;
    }

    /**
     * 关键字/物料来源转为 BOQ 编号集；无筛选条件时不限制。
     */
    private void applyBoqItemFilter(ErpProjectStockPageReqVO reqVO) {
        boolean hasKeyword = reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank();
        if (reqVO.getMaterialSource() == null && !hasKeyword) {
            reqVO.setBoqItemIds(null);
            return;
        }
        List<ErpBoqItemDO> boqItems = boqItemMapper.selectListByMaterialFilter(
                reqVO.getProjectId(), reqVO.getMaterialSource(), reqVO.getKeyword());
        reqVO.setBoqItemIds(boqItems.stream().map(ErpBoqItemDO::getId).toList());
        if (reqVO.getBoqItemIds().isEmpty()) {
            // 空集合不能生成合法 IN，用不可能命中的哨兵
            reqVO.setBoqItemIds(List.of(-1L));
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
            if (item.getBoqItemId() == null || item.getSourceItemId() == null
                    || item.getQuantity() == null || item.getQuantity().signum() <= 0) {
                throw exception(STOCK_LEDGER_SOURCE_ITEM_INVALID, item.getSourceItemId());
            }
            // 按来源/货主分流校验：计量消耗 A→甲供、B→乙供；甲供入退→甲供；采购入退→乙供
            ErpBoqItemDO boqItem;
            if (isProjectConsumptionSource(cmd.getSourceType())) {
                boqItem = boqItemService.validateStockConsumptionItem(
                        item.getBoqItemId(), cmd.getProjectId(), cmd.getOwnerType());
            } else if (isOwnerSuppliedSource(cmd.getSourceType()) && OWNER_TYPE_A.equals(cmd.getOwnerType())) {
                boqItem = boqItemService.validateStockItemForOwnerA(item.getBoqItemId(), cmd.getProjectId());
            } else {
                boqItem = boqItemService.validateStockItemForPurchaseB(
                        item.getBoqItemId(), cmd.getProjectId(), contractId);
            }
            // WORK 项无 stock_unit 时回退 unit，禁止直接读 getStockUnit()
            String stockUnit = boqItemService.resolveEffectiveStockUnit(boqItem);
            String unit = item.getUnit() != null ? item.getUnit() : stockUnit;
            if (!Objects.equals(unit, stockUnit)) {
                throw exception(STOCK_LEDGER_UNIT_MISMATCH, item.getBoqItemId(), unit, stockUnit);
            }
            item.setUnit(unit);
            if (item.getItemCode() == null) {
                item.setItemCode(boqItem.getItemCode());
            }
            if (item.getItemName() == null) {
                item.setItemName(boqItem.getItemName());
            }
        }
        cmd.setPostingVersion(cmd.getPostingVersion() != null ? cmd.getPostingVersion() : 0);
        cmd.setBizTime(cmd.getBizTime() != null ? cmd.getBizTime() : LocalDateTime.now());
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
            throw exception(STOCK_BATCH_REMAIN_INSUFFICIENT, stock.getBoqItemId(),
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
                .boqItemId(item.getBoqItemId())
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
                .boqItemId(original.getBoqItemId())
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
