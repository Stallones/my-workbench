package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_AUX_CONSUME_BOOK_EMPTY;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_AUX_CONSUME_ITEM_DUPLICATE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_AUX_CONSUME_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_AUX_CONSUME_STATUS_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 乙供辅材核销 Service 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpStockAuxConsumeServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long WAREHOUSE_ID = 2L;
    private static final Long BOQ_ITEM_ID = 3L;
    private static final String CONSUME_NO = "FLHX20261121000001";

    @Mock
    private ErpStockAuxConsumeMapper consumeMapper;
    @Mock
    private ErpStockAuxConsumeItemMapper consumeItemMapper;
    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @InjectMocks
    private ErpStockAuxConsumeServiceImpl auxConsumeService;

    @Test
    void createAuxConsume_bMaterial_postsOutWithZeroCostAndBookDelta() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID).setCode("F-001")
                .setName("焊条").setSpec("J422").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("10"));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_AUX_CONSUME_NO_PREFIX)).thenReturn(CONSUME_NO);
        doAnswer(invocation -> {
            ErpStockAuxConsumeDO consume = invocation.getArgument(0);
            consume.setId(100L);
            return 1;
        }).when(consumeMapper).insert(any(ErpStockAuxConsumeDO.class));
        AtomicLong nextItemId = new AtomicLong(200L);
        when(consumeItemMapper.insertBatch(anyList())).thenAnswer(invocation -> {
            List<ErpStockAuxConsumeItemDO> items = invocation.getArgument(0);
            items.forEach(item -> item.setId(nextItemId.getAndIncrement()));
            return true;
        });

        Long id = auxConsumeService.createAuxConsume(
                buildReqVO(ErpStockAuxConsumeOpTypeEnum.PHYSICAL_ADJUST.getType(), new BigDecimal("3")));

        assertThat(id).isEqualTo(100L);
        InOrder inOrder = Mockito.inOrder(stockMapper, stockLedgerService);
        inOrder.verify(stockMapper).selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate(
                "CATALOG", BOQ_ITEM_ID, WAREHOUSE_ID, "B");
        inOrder.verify(stockLedgerService).getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID);
        ArgumentCaptor<ErpStockPostCmd> cmdCaptor = ArgumentCaptor.forClass(ErpStockPostCmd.class);
        verify(stockLedgerService).post(cmdCaptor.capture());
        ErpStockPostCmd cmd = cmdCaptor.getValue();
        assertThat(cmd.getDirection()).isEqualTo("OUT");
        assertThat(cmd.getOwnerType()).isEqualTo("B");
        assertThat(cmd.getBizType()).isEqualTo(ErpStockRecordBizTypeEnum.AUX_CONSUME.getType());
        assertThat(cmd.getSourceId()).isEqualTo(100L);
        assertThat(cmd.getItems()).hasSize(1);
        assertThat(cmd.getItems().get(0).getQuantity()).isEqualByComparingTo("7.000000");
        assertThat(cmd.getItems().get(0).getUnitCostTaxIncl()).isEqualByComparingTo("0");
        assertThat(cmd.getItems().get(0).getAmountTaxIncl()).isEqualByComparingTo("0");
        assertThat(cmd.getItems().get(0).getSourceItemId()).isEqualTo(200L);
    }

    @Test
    void createAuxConsume_aMaterialInvisible_throwsBookEmpty() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID)
                .setName("甲供阀门").setUnit("个");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        // 该物料只有 A 料库存，B 维度可用量为 0
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(BigDecimal.ZERO);

        assertThatThrownBy(() -> auxConsumeService.createAuxConsume(buildReqVO(BigDecimal.ZERO)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_BOOK_EMPTY.getCode());
        verify(stockLedgerService, never()).post(any());
    }

    @Test
    void createAuxConsume_actualRemainNotLessThanBook_throws() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID)
                .setName("焊条").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("10"));

        assertThatThrownBy(() -> auxConsumeService.createAuxConsume(
                buildReqVO(ErpStockAuxConsumeOpTypeEnum.PHYSICAL_ADJUST.getType(), new BigDecimal("10"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_QUANTITY_INVALID.getCode());
    }

    @Test
    void createAuxConsume_markEmptyNonZero_throws() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID)
                .setName("焊条").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("10"));

        assertThatThrownBy(() -> auxConsumeService.createAuxConsume(buildReqVO(new BigDecimal("3"))))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_QUANTITY_INVALID.getCode());
        verify(stockLedgerService, never()).post(any());
    }

    @Test
    void createAuxConsume_locksItemsInAscendingBoqIdOrder() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO item10 = new ErpPurchaseCatalogDO().setId(10L).setCode("F-010")
                .setName("辅材10").setUnit("kg");
        ErpPurchaseCatalogDO item20 = new ErpPurchaseCatalogDO().setId(20L).setCode("F-020")
                .setName("辅材20").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(10L)).thenReturn(item10);
        when(purchaseCatalogService.validatePurchaseCatalogUsable(20L)).thenReturn(item20);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", 10L)).thenReturn(BigDecimal.TEN);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", 20L)).thenReturn(BigDecimal.TEN);
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_AUX_CONSUME_NO_PREFIX)).thenReturn(CONSUME_NO);
        doAnswer(invocation -> {
            ErpStockAuxConsumeDO consume = invocation.getArgument(0);
            consume.setId(101L);
            return 1;
        }).when(consumeMapper).insert(any(ErpStockAuxConsumeDO.class));
        AtomicLong nextItemId = new AtomicLong(300L);
        when(consumeItemMapper.insertBatch(anyList())).thenAnswer(invocation -> {
            List<ErpStockAuxConsumeItemDO> items = invocation.getArgument(0);
            items.forEach(item -> item.setId(nextItemId.getAndIncrement()));
            return true;
        });

        ErpStockAuxConsumeSaveReqVO reqVO = buildReqVO(BigDecimal.ZERO);
        ErpStockAuxConsumeSaveReqVO.Item i20 = new ErpStockAuxConsumeSaveReqVO.Item();
        i20.setCatalogId(20L);
        i20.setActualRemainCount(BigDecimal.ZERO);
        ErpStockAuxConsumeSaveReqVO.Item i10 = new ErpStockAuxConsumeSaveReqVO.Item();
        i10.setCatalogId(10L);
        i10.setActualRemainCount(BigDecimal.ZERO);
        reqVO.setItems(List.of(i20, i10));

        auxConsumeService.createAuxConsume(reqVO);

        InOrder inOrder = Mockito.inOrder(stockMapper);
        inOrder.verify(stockMapper).selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate("CATALOG", 10L, WAREHOUSE_ID, "B");
        inOrder.verify(stockMapper).selectByItemKeyAndWarehouseIdAndOwnerTypeForUpdate("CATALOG", 20L, WAREHOUSE_ID, "B");
    }

    @Test
    void createAuxConsume_duplicateItem_throws() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpStockAuxConsumeSaveReqVO reqVO = buildReqVO(BigDecimal.ZERO);
        ErpStockAuxConsumeSaveReqVO.Item second = new ErpStockAuxConsumeSaveReqVO.Item();
        second.setBoqItemId(BOQ_ITEM_ID);
        second.setActualRemainCount(BigDecimal.ZERO);
        reqVO.setItems(List.of(reqVO.getItems().get(0), second));

        assertThatThrownBy(() -> auxConsumeService.createAuxConsume(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_ITEM_DUPLICATE.getCode());
    }

    @Test
    void voidAuxConsume_reversesOriginalBatches() {
        ErpStockAuxConsumeDO consume = ErpStockAuxConsumeDO.builder()
                .id(100L).no(CONSUME_NO).status(20).postingVersion(1).build();
        when(consumeMapper.selectByIdForUpdate(100L)).thenReturn(consume);

        auxConsumeService.voidAuxConsume(100L);

        verify(consumeItemMapper).deleteByConsumeId(100L);
        verify(consumeMapper).deleteById(100L);
        ArgumentCaptor<ErpStockReverseCmd> cmdCaptor = ArgumentCaptor.forClass(ErpStockReverseCmd.class);
        verify(stockLedgerService).reverse(cmdCaptor.capture());
        ErpStockReverseCmd cmd = cmdCaptor.getValue();
        assertThat(cmd.getOriginalBizType()).isEqualTo(ErpStockRecordBizTypeEnum.AUX_CONSUME.getType());
        assertThat(cmd.getReverseBizType()).isEqualTo(ErpStockRecordBizTypeEnum.AUX_CONSUME_CANCEL.getType());
        assertThat(cmd.getSourceId()).isEqualTo(100L);
    }

    @Test
    void createAuxConsume_directUse_postsExactConsumeAndComputesRemain() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID).setCode("F-001")
                .setName("焊条").setSpec("J422").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("10"));
        when(noRedisDAO.generate(ErpNoRedisDAO.STOCK_AUX_CONSUME_NO_PREFIX)).thenReturn(CONSUME_NO);
        doAnswer(invocation -> {
            ErpStockAuxConsumeDO consume = invocation.getArgument(0);
            consume.setId(102L);
            return 1;
        }).when(consumeMapper).insert(any(ErpStockAuxConsumeDO.class));
        AtomicLong nextItemId = new AtomicLong(400L);
        when(consumeItemMapper.insertBatch(anyList())).thenAnswer(invocation -> {
            List<ErpStockAuxConsumeItemDO> items = invocation.getArgument(0);
            items.forEach(item -> item.setId(nextItemId.getAndIncrement()));
            return true;
        });

        ErpStockAuxConsumeSaveReqVO reqVO = new ErpStockAuxConsumeSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setBizDate(LocalDate.of(2026, 11, 24));
        reqVO.setOpType(ErpStockAuxConsumeOpTypeEnum.DIRECT_USE.getType());
        ErpStockAuxConsumeSaveReqVO.Item item = new ErpStockAuxConsumeSaveReqVO.Item();
        item.setCatalogId(BOQ_ITEM_ID);
        item.setConsumeCount(new BigDecimal("3.5"));
        reqVO.setItems(List.of(item));

        Long id = auxConsumeService.createAuxConsume(reqVO);
        assertThat(id).isEqualTo(102L);
        ArgumentCaptor<ErpStockPostCmd> cmdCaptor = ArgumentCaptor.forClass(ErpStockPostCmd.class);
        verify(stockLedgerService).post(cmdCaptor.capture());
        assertThat(cmdCaptor.getValue().getItems().get(0).getQuantity()).isEqualByComparingTo("3.500000");

        ArgumentCaptor<List<ErpStockAuxConsumeItemDO>> itemCaptor = ArgumentCaptor.forClass(List.class);
        verify(consumeItemMapper).insertBatch(itemCaptor.capture());
        assertThat(itemCaptor.getValue().get(0).getActualRemainCount()).isEqualByComparingTo("6.500000");
        assertThat(itemCaptor.getValue().get(0).getConsumeCount()).isEqualByComparingTo("3.500000");
    }

    @Test
    void createAuxConsume_directUseExceedsBook_throws() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(BOQ_ITEM_ID)
                .setName("焊条").setUnit("kg");
        when(purchaseCatalogService.validatePurchaseCatalogUsable(BOQ_ITEM_ID))
                .thenReturn(catalog);
        when(stockLedgerService.getAvailable(PROJECT_ID, WAREHOUSE_ID, "B", "CATALOG", BOQ_ITEM_ID))
                .thenReturn(new BigDecimal("5"));

        ErpStockAuxConsumeSaveReqVO reqVO = new ErpStockAuxConsumeSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setOpType(ErpStockAuxConsumeOpTypeEnum.DIRECT_USE.getType());
        ErpStockAuxConsumeSaveReqVO.Item item = new ErpStockAuxConsumeSaveReqVO.Item();
        item.setCatalogId(BOQ_ITEM_ID);
        item.setConsumeCount(new BigDecimal("6"));
        reqVO.setItems(List.of(item));

        assertThatThrownBy(() -> auxConsumeService.createAuxConsume(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_QUANTITY_INVALID.getCode());
        verify(stockLedgerService, never()).post(any());
    }

    @Test
    void voidAuxConsume_alreadyVoid_throws() {
        when(consumeMapper.selectByIdForUpdate(100L)).thenReturn(ErpStockAuxConsumeDO.builder()
                .id(100L).no(CONSUME_NO).status(40).postingVersion(1).build());

        assertThatThrownBy(() -> auxConsumeService.voidAuxConsume(100L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_AUX_CONSUME_STATUS_INVALID.getCode());
        verify(stockLedgerService, never()).reverse(any());
    }

    private static ErpStockAuxConsumeSaveReqVO buildReqVO(BigDecimal actualRemain) {
        return buildReqVO(ErpStockAuxConsumeOpTypeEnum.MARK_EMPTY.getType(), actualRemain);
    }

    private static ErpStockAuxConsumeSaveReqVO buildReqVO(String opType, BigDecimal actualRemain) {
        ErpStockAuxConsumeSaveReqVO reqVO = new ErpStockAuxConsumeSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setBizDate(LocalDate.of(2026, 11, 21));
        reqVO.setOpType(opType);
        ErpStockAuxConsumeSaveReqVO.Item item = new ErpStockAuxConsumeSaveReqVO.Item();
        item.setBoqItemId(BOQ_ITEM_ID);
        item.setActualRemainCount(actualRemain);
        reqVO.setItems(List.of(item));
        return reqVO;
    }

}
