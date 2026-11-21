package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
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
    private ErpStockLedgerService stockLedgerService;
    @Resource
    private ErpBoqItemService boqItemService;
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
        // 2. 逐行按 B 料账面结存计算核销数量
        Set<Long> boqItemIds = new HashSet<>();
        List<ErpStockAuxConsumeItemDO> items = new ArrayList<>(createReqVO.getItems().size());
        for (ErpStockAuxConsumeSaveReqVO.Item reqItem : createReqVO.getItems()) {
            if (!boqItemIds.add(reqItem.getBoqItemId())) {
                throw exception(STOCK_AUX_CONSUME_ITEM_DUPLICATE, reqItem.getBoqItemId());
            }
            // 固定按 B 货主校验；A 料库存不在本接口可见范围，天然不会被核销
            ErpBoqItemDO boqItem = boqItemService.validateStockConsumptionItem(
                    reqItem.getBoqItemId(), createReqVO.getProjectId(), OWNER_TYPE_B);
            BigDecimal bookCount = normalizeQuantity(stockLedgerService.getAvailable(
                    createReqVO.getProjectId(), createReqVO.getWarehouseId(),
                    OWNER_TYPE_B, boqItem.getId()));
            if (bookCount.signum() <= 0) {
                throw exception(STOCK_AUX_CONSUME_BOOK_EMPTY, boqItem.getId());
            }
            BigDecimal actualRemain = normalizeQuantity(reqItem.getActualRemainCount() != null
                    ? reqItem.getActualRemainCount() : BigDecimal.ZERO);
            if (actualRemain.signum() < 0 || actualRemain.compareTo(bookCount) >= 0) {
                throw exception(STOCK_AUX_CONSUME_QUANTITY_INVALID, boqItem.getId(),
                        actualRemain.toPlainString(), bookCount.toPlainString());
            }
            items.add(ErpStockAuxConsumeItemDO.builder()
                    .boqItemId(boqItem.getId())
                    .itemCode(boqItem.getItemCode())
                    .itemName(boqItem.getItemName())
                    .spec(StrUtil.blankToDefault(boqItem.getSpec(), ""))
                    .unit(boqItemService.resolveEffectiveStockUnit(boqItem))
                    .bookCount(bookCount)
                    .actualRemainCount(actualRemain)
                    .consumeCount(normalizeQuantity(bookCount.subtract(actualRemain)))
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
                    .boqItemId(item.getBoqItemId())
                    .sourceItemId(item.getId())
                    .quantity(item.getConsumeCount())
                    .unit(item.getUnit())
                    .unitCostTaxIncl(BigDecimal.ZERO)
                    .amountTaxIncl(BigDecimal.ZERO)
                    .itemCode(item.getItemCode())
                    .itemName(item.getItemName())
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
        consume.setStatus(STATUS_VOID);
        consumeMapper.updateById(consume);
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
