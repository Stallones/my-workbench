package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpPricingItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseCatalogMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpStockLedgerServiceImpl} 汇总与批次明细查询单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpStockLedgerServiceImplTest {

    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpStockRecordMapper stockRecordMapper;
    @Mock
    private ErpStockBatchMapper batchMapper;
    @Mock
    private ErpStockBatchItemMapper batchItemMapper;
    @Mock
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpBoqItemMapper boqItemMapper;
    @Mock
    private ErpPricingItemMapper pricingItemMapper;
    @Mock
    private ErpPurchaseCatalogMapper purchaseCatalogMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpStockLedgerServiceImpl stockLedgerService;

    @Test
    void getStockSummary_nullProjectId_aggregatesAllProjectsWithoutMutatingReqVO() {
        ErpProjectStockPageReqVO reqVO = new ErpProjectStockPageReqVO();
        reqVO.setKeyword("DN50");
        reqVO.setOnlyPositive(false);
        when(pricingItemMapper.selectListByProjectKeyword(null, "DN50"))
                .thenReturn(List.of(ErpPricingItemDO.builder().id(10L).build()));
        when(purchaseCatalogMapper.selectListByKeyword("DN50"))
                .thenReturn(List.of(ErpPurchaseCatalogDO.builder().id(20L).build()));
        when(stockMapper.selectProjectList(any())).thenReturn(List.of(
                ErpStockDO.builder().projectId(1L).warehouseId(11L).ownerType("A")
                        .itemSource("PRICING").itemId(10L).count(new BigDecimal("5")).build(),
                ErpStockDO.builder().projectId(2L).warehouseId(21L).ownerType("A")
                        .itemSource("PRICING").itemId(10L).count(new BigDecimal("3")).build(),
                ErpStockDO.builder().projectId(1L).warehouseId(11L).ownerType("B")
                        .itemSource("CATALOG").itemId(20L).count(new BigDecimal("8")).build(),
                ErpStockDO.builder().projectId(2L).warehouseId(21L).ownerType("B")
                        .itemSource("CATALOG").itemId(20L).count(new BigDecimal("2")).build()));
        when(batchItemMapper.selectSumRemainValuation(1L, 11L, "B", "CATALOG", 20L))
                .thenReturn(new BigDecimal("800.00"));
        when(batchItemMapper.selectSumRemainValuation(2L, 21L, "B", "CATALOG", 20L))
                .thenReturn(new BigDecimal("200.00"));

        ErpStockSummaryRespVO summary = stockLedgerService.getStockSummary(reqVO);

        // 不修改调用方传入的 reqVO
        assertThat(reqVO.getOnlyPositive()).isFalse();
        assertThat(reqVO.getPricingItemIds()).isNull();
        assertThat(reqVO.getCatalogIds()).isNull();
        // 汇总内部查询强制 onlyPositive = true
        ArgumentCaptor<ErpProjectStockPageReqVO> queryCaptor =
                ArgumentCaptor.forClass(ErpProjectStockPageReqVO.class);
        verify(stockMapper).selectProjectList(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getOnlyPositive()).isTrue();
        assertThat(queryCaptor.getValue().getPricingItemIds()).containsExactly(10L);
        assertThat(queryCaptor.getValue().getCatalogIds()).containsExactly(20L);
        assertThat(summary.getAMaterialCount()).isEqualTo(1L);
        assertThat(summary.getBMaterialCount()).isEqualTo(1L);
        assertThat(summary.getBValuationAmount()).isEqualByComparingTo("1000.000000");
    }

    @Test
    void getStockSummary_nullProjectId_filterMatchesNone_usesSentinel() {
        ErpProjectStockPageReqVO reqVO = new ErpProjectStockPageReqVO();
        reqVO.setMaterialSource("PURCHASE");
        reqVO.setKeyword("NONE");
        when(purchaseCatalogMapper.selectListByKeyword("NONE"))
                .thenReturn(Collections.emptyList());
        when(stockMapper.selectProjectList(any())).thenReturn(Collections.emptyList());

        ErpStockSummaryRespVO summary = stockLedgerService.getStockSummary(reqVO);

        ArgumentCaptor<ErpProjectStockPageReqVO> queryCaptor =
                ArgumentCaptor.forClass(ErpProjectStockPageReqVO.class);
        verify(stockMapper).selectProjectList(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getItemSource()).isEqualTo("CATALOG");
        assertThat(queryCaptor.getValue().getCatalogIds()).containsExactly(-1L);
        assertThat(summary.getAMaterialCount()).isZero();
        assertThat(summary.getBMaterialCount()).isZero();
        assertThat(summary.getBValuationAmount()).isEqualByComparingTo("0");
    }

    @Test
    void getBatchItemList_batchIds_delegatesAndHandlesEmpty() {
        assertThat(stockLedgerService.getBatchItemList(Collections.emptyList())).isEmpty();
        verify(batchItemMapper, never()).selectListByBatchIds(any());

        List<ErpStockBatchItemDO> items = List.of(ErpStockBatchItemDO.builder().id(1L).batchId(100L).build());
        when(batchItemMapper.selectListByBatchIds(List.of(100L))).thenReturn(items);

        assertThat(stockLedgerService.getBatchItemList(List.of(100L))).isSameAs(items);
    }

}
