package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostItem;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * 乙供辅材核销 Service 实现。
 */
@Service
@Validated
public class ErpStockAuxConsumeServiceImpl implements ErpStockAuxConsumeService {

    private static final int AMOUNT_SCALE = 6;
    private static final int STATUS_ACTIVE = 20;
    private static final int STATUS_VOID = 40;
    private static final String OWNER_TYPE_B = "B";

    @Resource
    private ErpStockAuxConsumeMapper consumeMapper;
    @Resource
    private ErpStockAuxConsumeItemMapper consumeItemMapper;
    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAuxConsume(ErpStockAuxConsumeSaveReqVO createReqVO) {
        // 1. 表头校验
        validateOpType(createReqVO.getOpType());
        if (projectWarehouseMapper.selectByProjectIdAndWarehouseId(
                createReqVO.getProjectId(), createReqVO.getWarehouseId()) == null) {
            throw exception(STOCK_BATCH_WAREHOUSE_INVALID, createReqVO.getWarehouseId(),
                    createReqVO.getProjectId());
        }
        if (CollUtil.isEmpty(createReqVO.getItems())) {
            throw exception(STOCK_AUX_CONSUME_ITEM_EMPTY);
        }
        // 2. 去重并按 catalogId 升序锁定库存聚合行，避免并发核销 TOCTOU 与死锁
        Set<Long> catalogIds = new HashSet<>();
        List<ErpStockAuxConsumeSaveReqVO.Item> sortedReqItems = new ArrayList<>(createReqVO.getItems().size());
        for (ErpStockAuxConsumeSaveReqVO.Item reqItem : createReqVO.getItems()) {
            Long catalogId = reqItem.getCatalogId() != null ? reqItem.getCatalogId() : reqItem.getBoqItemId();
            if (catalogId == null) {
                throw exception(STOCK_AUX_CONSUME_ITEM_INVALID, 0L);
            }
            reqItem.setCatalogId(catalogId);
            if (!catalogIds.add(catalogId)) {
                throw exception(STOCK_AUX_CONSUME_ITEM_DUPLICATE, catalogId);
            }
            sortedReqItems.add(reqItem);
        }
        sortedReqItems.sort(Comparator.comparing(ErpStockAuxConsumeSaveReqVO.Item::getCatalogId));
        boolean directUse = ErpStockAuxConsumeOpTypeEnum.DIRECT_USE.getType().equals(createReqVO.getOpType());
        boolean markEmpty = ErpStockAuxConsumeOpTypeEnum.MARK_EMPTY.getType().equals(createReqVO.getOpType());
        List<ErpStockAuxConsumeItemDO> items = new ArrayList<>(sortedReqItems.size());
        for (ErpStockAuxConsumeSaveReqVO.Item reqItem : sortedReqItems) {
            Long catalogId = reqItem.getCatalogId();
            ErpPurchaseCatalogDO catalog = purchaseCatalogService.validatePurchaseCatalogUsable(catalogId);
            // 先按与总账一致的锁序锁住 B 料聚合行，再读取账面可用量计算核销差额
            stockMapper.selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(
                    ErpStockItemSourceEnum.CATALOG.getSource(), catalogId,
                    createReqVO.getWarehouseId(), OWNER_TYPE_B);
            BigDecimal bookCount = normalizeQuantity(stockLedgerService.getAvailable(
                    createReqVO.getProjectId(), createReqVO.getWarehouseId(),
                    OWNER_TYPE_B, ErpStockItemSourceEnum.CATALOG.getSource(), catalogId));
            if (bookCount.signum() <= 0) {
                throw exception(STOCK_AUX_CONSUME_BOOK_EMPTY, catalogId);
            }
            BigDecimal actualRemain;
            BigDecimal consumeCount;
            if (directUse) {
                consumeCount = normalizeQuantity(reqItem.getConsumeCount());
                if (consumeCount.signum() <= 0 || consumeCount.compareTo(bookCount) > 0) {
                    throw exception(STOCK_AUX_CONSUME_QUANTITY_INVALID, catalogId,
                            consumeCount.toPlainString(), bookCount.toPlainString());
                }
                actualRemain = normalizeQuantity(bookCount.subtract(consumeCount));
            } else {
                actualRemain = normalizeQuantity(reqItem.getActualRemainCount() != null
                        ? reqItem.getActualRemainCount() : BigDecimal.ZERO);
                if (markEmpty && actualRemain.signum() != 0) {
                    throw exception(STOCK_AUX_CONSUME_QUANTITY_INVALID, catalogId,
                            actualRemain.toPlainString(), bookCount.toPlainString());
                }
                if (actualRemain.signum() < 0 || actualRemain.compareTo(bookCount) >= 0) {
                    throw exception(STOCK_AUX_CONSUME_QUANTITY_INVALID, catalogId,
                            actualRemain.toPlainString(), bookCount.toPlainString());
                }
                consumeCount = normalizeQuantity(bookCount.subtract(actualRemain));
            }
            items.add(ErpStockAuxConsumeItemDO.builder()
                    .itemSource(ErpStockItemSourceEnum.CATALOG.getSource())
                    .itemId(catalogId)
                    .catalogId(catalogId)
                    .boqItemId(null)
                    .itemCode(catalog.getCode())
                    .itemName(catalog.getName())
                    .spec(StrUtil.blankToDefault(catalog.getSpec(), ""))
                    .unit(StrUtil.nullToEmpty(catalog.getUnit()))
                    .bookCount(bookCount)
                    .actualRemainCount(actualRemain)
                    .consumeCount(consumeCount)
                    .build());
        }
        // 3. 主表 + 明细
        String no = noRedisDAO.generate(ErpNoRedisDAO.STOCK_AUX_CONSUME_NO_PREFIX);
        if (consumeMapper.selectByNo(no) != null) {
            throw exception(STOCK_AUX_CONSUME_STATUS_INVALID, no, "NO_EXISTS");
        }
        ErpStockAuxConsumeDO consume = ErpStockAuxConsumeDO.builder()
                .no(no)
                .projectId(createReqVO.getProjectId())
                .warehouseId(createReqVO.getWarehouseId())
                .bizDate(createReqVO.getBizDate() != null ? createReqVO.getBizDate() : LocalDate.now())
                .opType(createReqVO.getOpType())
                .sourcePurchaseInId(createReqVO.getSourcePurchaseInId())
                .status(STATUS_ACTIVE)
                .postingVersion(1)
                .remark(StrUtil.blankToDefault(createReqVO.getRemark(), ""))
                .build();
        consumeMapper.insert(consume);
        items.forEach(item -> item.setConsumeId(consume.getId()));
        consumeItemMapper.insertBatch(items);

        // 4. 只走数量账：FIFO 扣减 B 批次并写 130 流水，不写成本账
        List<ErpStockPostItem> postItems = new ArrayList<>(items.size());
        for (ErpStockAuxConsumeItemDO item : items) {
            postItems.add(ErpStockPostItem.builder()
                    .itemSource(item.getItemSource())
                    .itemId(item.getItemId())
                    .boqItemId(null)
                    .sourceItemId(item.getId())
                    .quantity(item.getConsumeCount())
                    .unit(item.getUnit())
                    .unitCostTaxIncl(BigDecimal.ZERO)
                    .amountTaxIncl(BigDecimal.ZERO)
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
                    .spec(item.getSpec())
                    .build());
        }
        stockLedgerService.post(ErpStockPostCmd.builder()
                .direction("OUT")
                .sourceType(ErpStockSourceTypeEnum.AUX_CONSUME.getType())
                .sourceId(consume.getId())
                .sourceNo(consume.getNo())
                .postingVersion(consume.getPostingVersion())
                .bizType(ErpStockRecordBizTypeEnum.AUX_CONSUME.getType())
                .bizTime(consume.getBizDate().atStartOfDay())
                .projectId(consume.getProjectId())
                .warehouseId(consume.getWarehouseId())
                .ownerType(OWNER_TYPE_B)
                .items(postItems)
                .build());
        return consume.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidAuxConsume(Long id) {
        ErpStockAuxConsumeDO consume = consumeMapper.selectByIdForUpdate(id);
        if (consume == null) {
            throw exception(STOCK_AUX_CONSUME_NOT_EXISTS);
        }
        if (!Objects.equals(consume.getStatus(), STATUS_ACTIVE)) {
            throw exception(STOCK_AUX_CONSUME_STATUS_INVALID, consume.getNo(), consume.getStatus());
        }
        // 精确回补当时扣减的原 B 批次，写 131 流水
        stockLedgerService.reverse(ErpStockReverseCmd.builder()
                .sourceType(ErpStockSourceTypeEnum.AUX_CONSUME.getType())
                .sourceId(consume.getId())
                .sourceNo(consume.getNo())
                .originalBizType(ErpStockRecordBizTypeEnum.AUX_CONSUME.getType())
                .reverseBizType(ErpStockRecordBizTypeEnum.AUX_CONSUME_CANCEL.getType())
                .postingVersion(consume.getPostingVersion() != null ? consume.getPostingVersion() : 1)
                .bizTime(LocalDateTime.now())
                .build());
        // 撤回并软删除登记单及明细（不保留作废状态）
        consumeItemMapper.deleteByConsumeId(id);
        consumeMapper.deleteById(id);
    }

    @Override
    public PageResult<ErpStockAuxConsumeDO> getAuxConsumePage(ErpStockAuxConsumePageReqVO pageReqVO) {
        return consumeMapper.selectPage(pageReqVO);
    }

    @Override
    public ErpStockAuxConsumeDO getAuxConsume(Long id) {
        return consumeMapper.selectById(id);
    }

    @Override
    public List<ErpStockAuxConsumeItemDO> getAuxConsumeItemList(Long consumeId) {
        return consumeItemMapper.selectListByConsumeId(consumeId);
    }

    @Override
    public List<ErpStockAuxConsumeItemDO> getAuxConsumeItemList(Collection<Long> consumeIds) {
        return consumeItemMapper.selectListByConsumeIds(consumeIds);
    }

    private static void validateOpType(String opType) {
        if (!ErpStockAuxConsumeOpTypeEnum.isValid(opType)) {
            throw exception(STOCK_AUX_CONSUME_OP_INVALID, opType);
        }
    }

    private static BigDecimal normalizeQuantity(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

}
