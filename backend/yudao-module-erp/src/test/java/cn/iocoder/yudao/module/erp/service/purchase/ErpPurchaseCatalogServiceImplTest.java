package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseCatalogMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockAuxConsumeItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_CATALOG_CATEGORY_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_CATALOG_DELETE_FAIL_REFERENCED_DETAIL;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_CATALOG_DISABLED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseCatalogServiceImpl} 采购清单单元测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpPurchaseCatalogServiceImplTest {

    @Mock
    private ErpPurchaseCatalogMapper purchaseCatalogMapper;
    @Mock
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Mock
    private ErpStockAuxConsumeItemMapper stockAuxConsumeItemMapper;
    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpPurchaseCatalogServiceImpl catalogService;

    @Test
    void create_normalizesFieldsAndDefaults() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0001");
        when(purchaseCatalogMapper.insert(any(ErpPurchaseCatalogDO.class))).thenAnswer(invocation -> {
            ErpPurchaseCatalogDO catalog = invocation.getArgument(0);
            catalog.setId(100L);
            return 1;
        });
        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setName(" 焊条 ")
                .setSpec(null)
                .setUnit(" kg ")
                .setSupplierId(1L)
                .setRefUnitPrice(new BigDecimal("5.20"));

        Long id = catalogService.createPurchaseCatalog(reqVO);

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).insert(captor.capture());
        ErpPurchaseCatalogDO catalog = captor.getValue();
        assertThat(id).isEqualTo(100L);
        assertThat(catalog.getCode()).isEqualTo("CGQD0001");
        assertThat(catalog.getName()).isEqualTo("焊条");
        assertThat(catalog.getSpec()).isEmpty();
        assertThat(catalog.getUnit()).isEqualTo("kg");
        assertThat(catalog.getCategory()).isEqualTo("OTHER");
        assertThat(catalog.getRefUnitPrice()).isEqualByComparingTo("5.20");
        assertThat(catalog.getDefaultInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.NONE.getType());
        assertThat(catalog.getDefaultTaxPercent()).isEqualByComparingTo("0");
        assertThat(catalog.getCumulativeCount()).isEqualByComparingTo("0");
        assertThat(catalog.getCumulativeAmount()).isEqualByComparingTo("0");
        assertThat(catalog.getSourceType()).isEqualTo("MANUAL");
        assertThat(catalog.getStatus()).isZero();
        verify(supplierService).validateSupplier(1L);
    }

    @Test
    void create_duplicateNameSpecUnit_throws() {
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(new ErpPurchaseCatalogDO().setId(9L));

        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setName("焊条").setUnit("kg").setSupplierId(1L);

        assertThatThrownBy(() -> catalogService.createPurchaseCatalog(reqVO))
                .isInstanceOf(ServiceException.class);
        verify(purchaseCatalogMapper, never()).insert((ErpPurchaseCatalogDO) any());
    }

    @Test
    void delete_referencedByOrderItem_throws() {
        when(purchaseCatalogMapper.selectById(100L)).thenReturn(new ErpPurchaseCatalogDO().setId(100L));
        when(purchaseOrderItemMapper.selectCount(any(SFunction.class), eq(100L))).thenReturn(1L);

        assertThatThrownBy(() -> catalogService.deletePurchaseCatalog(100L))
                .isInstanceOf(ServiceException.class);
        verify(purchaseCatalogMapper, never()).deleteById(100L);
    }

    @Test
    void delete_unreferenced_deletes() {
        when(purchaseCatalogMapper.selectById(100L)).thenReturn(new ErpPurchaseCatalogDO().setId(100L));
        when(purchaseOrderItemMapper.selectCount(any(SFunction.class), eq(100L))).thenReturn(0L);
        when(purchaseInItemMapper.selectCountByCatalogId(100L)).thenReturn(0L);
        when(purchaseReturnItemMapper.selectCountByCatalogId(100L)).thenReturn(0L);
        when(stockAuxConsumeItemMapper.selectCountByCatalogId(100L)).thenReturn(0L);
        when(stockMapper.selectCountPositiveByItemKey("CATALOG", 100L)).thenReturn(0L);
        when(consumptionMapper.selectCountActiveByItemKey("CATALOG", 100L)).thenReturn(0L);

        catalogService.deletePurchaseCatalog(100L);

        verify(purchaseCatalogMapper).deleteById(100L);
        verify(stockMapper, never()).selectCountByItemKey("CATALOG", 100L);
    }

    @Test
    void delete_referencedByPositiveStockReturnOrAuxConsume_throwsDetailedMessage() {
        when(purchaseCatalogMapper.selectById(101L)).thenReturn(new ErpPurchaseCatalogDO().setId(101L));
        when(purchaseOrderItemMapper.selectCount(any(SFunction.class), eq(101L))).thenReturn(0L);
        when(purchaseInItemMapper.selectCountByCatalogId(101L)).thenReturn(0L);
        when(purchaseReturnItemMapper.selectCountByCatalogId(101L)).thenReturn(1L);
        when(stockAuxConsumeItemMapper.selectCountByCatalogId(101L)).thenReturn(1L);
        when(stockMapper.selectCountPositiveByItemKey("CATALOG", 101L)).thenReturn(1L);
        when(consumptionMapper.selectCountActiveByItemKey("CATALOG", 101L)).thenReturn(0L);

        assertThatThrownBy(() -> catalogService.deletePurchaseCatalog(101L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DELETE_FAIL_REFERENCED_DETAIL.getCode())
                .hasMessageContaining("采购退货单")
                .hasMessageContaining("辅材消耗单")
                .hasMessageContaining("当前库存");
        verify(purchaseCatalogMapper, never()).deleteById(101L);
    }

    @Test
    void upsertForPurchaseOrder_existing_refreshesPriceAndCategory() {
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO().setId(10L)
                .setName("焊条").setSpec("").setUnit("kg").setCategory("OTHER");
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(existing);
        when(purchaseCatalogMapper.selectById(10L)).thenReturn(existing);

        ErpPurchaseCatalogDO result = catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        ErpPurchaseCatalogDO update = captor.getValue();
        assertThat(result).isSameAs(existing);
        assertThat(update.getId()).isEqualTo(10L);
        assertThat(update.getRefUnitPrice()).isEqualByComparingTo("6.00");
        assertThat(update.getDefaultInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(update.getDefaultTaxPercent()).isEqualByComparingTo("13");
        assertThat(update.getCategory()).isEqualTo("PIPE_FITTING");
        verify(purchaseCatalogMapper, never()).insert((ErpPurchaseCatalogDO) any());
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_leavesExistingCatalogUntouched() {
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO().setId(10L)
                .setName("焊条").setSpec("").setUnit("kg").setCategory("OTHER")
                .setRefUnitPrice(new BigDecimal("8.00"))
                .setDefaultInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .setDefaultTaxPercent(new BigDecimal("13"))
                .setStatus(0);
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(existing);

        ErpPurchaseCatalogDO result = catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true);

        assertThat(result).isSameAs(existing);
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).insert(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_allowsFirstPurchaseDisabledOrderAutoCatalog() {
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO().setId(10L)
                .setName("焊条").setSpec("").setUnit("kg").setCategory("OTHER")
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO);
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(existing);

        ErpPurchaseCatalogDO result = catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true);

        assertThat(result).isSameAs(existing);
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).insert(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_rejectsDisabledManualCatalog() {
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO().setId(10L)
                .setName("焊条").setSpec("").setUnit("kg").setCategory("OTHER")
                .setSourceType("MANUAL")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO);
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(existing);

        assertThatThrownBy(() -> catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).insert(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_rejectsDisabledOrderAutoWithHistory() {
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO().setId(10L)
                .setName("焊条").setSpec("").setUnit("kg").setCategory("OTHER")
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(new BigDecimal("5"))
                .setCumulativeAmount(new BigDecimal("50"))
                .setLastPurchaseDate(LocalDate.of(2026, 11, 21));
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(existing);

        assertThatThrownBy(() -> catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).insert(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_concurrentFirstPurchaseOrderAuto_allowed() {
        ErpPurchaseCatalogDO concurrent = new ErpPurchaseCatalogDO().setId(11L)
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO);
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(null, concurrent);
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0003");
        when(purchaseCatalogMapper.insert(any(ErpPurchaseCatalogDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        ErpPurchaseCatalogDO result = catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true);

        assertThat(result).isSameAs(concurrent);
        verify(purchaseCatalogMapper).insert(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_concurrentDisabledManualCatalog_throws() {
        ErpPurchaseCatalogDO concurrent = new ErpPurchaseCatalogDO().setId(11L)
                .setSourceType("MANUAL")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO);
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(null, concurrent);
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0004");
        when(purchaseCatalogMapper.insert(any(ErpPurchaseCatalogDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseCatalogMapper).insert(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_concurrentDisabledHistoricalCatalog_throws() {
        ErpPurchaseCatalogDO concurrent = new ErpPurchaseCatalogDO().setId(11L)
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO)
                .setLastPurchaseDate(LocalDate.of(2026, 11, 21));
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(null, concurrent);
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0005");
        when(purchaseCatalogMapper.insert(any(ErpPurchaseCatalogDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        assertThatThrownBy(() -> catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.NORMAL.getType(), new BigDecimal("3"), true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseCatalogMapper).insert(any(ErpPurchaseCatalogDO.class));
        verify(purchaseCatalogMapper, never()).updateById(any(ErpPurchaseCatalogDO.class));
    }

    @Test
    void upsertForPurchaseOrder_deferredSync_createsDisabledCatalogWithNeutralFinancials() {
        when(purchaseCatalogMapper.selectBySupplierIdAndNameAndSpecAndUnit(1L, "焊条", "", "kg"))
                .thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0002");

        ErpPurchaseCatalogDO result = catalogService.upsertForPurchaseOrder(1L, "PIPE_FITTING",
                "焊条", null, "kg", new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"), true);

        assertThat(result.getStatus()).isEqualTo(1);
        assertThat(result.getRefUnitPrice()).isEqualByComparingTo("0");
        assertThat(result.getDefaultInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.NONE.getType());
        assertThat(result.getDefaultTaxPercent()).isEqualByComparingTo("0");
        assertThat(result.getSourceType()).isEqualTo("ORDER_AUTO");
        verify(supplierService).validateSupplier(1L);
        verify(purchaseCatalogMapper).insert(result);
    }

    @Test
    void approveWriteBack_accumulatesAndRollbackFloorsAtZero() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setCumulativeCount(new BigDecimal("10"))
                .setCumulativeAmount(new BigDecimal("100"));
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.applyOrderApproveWriteBack(10L, new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"),
                new BigDecimal("5"), new BigDecimal("33.90"), LocalDate.of(2026, 11, 21));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        ErpPurchaseCatalogDO update = captor.getValue();
        assertThat(update.getCumulativeCount()).isEqualByComparingTo("15");
        assertThat(update.getCumulativeAmount()).isEqualByComparingTo("133.90");
        assertThat(update.getLastPurchaseDate()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(update.getRefUnitPrice()).isEqualByComparingTo("6.00");
        assertThat(update.getDefaultInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(update.getDefaultTaxPercent()).isEqualByComparingTo("13");
        assertThat(update.getStatus()).isNull();
    }

    @Test
    void approveWriteBack_firstPurchaseDisabledOrderAuto_enablesCatalog() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setSourceType("ORDER_AUTO")
                .setStatus(1);
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.applyOrderApproveWriteBack(10L, new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"),
                new BigDecimal("5"), new BigDecimal("33.90"), LocalDate.of(2026, 11, 21));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        ErpPurchaseCatalogDO update = captor.getValue();
        assertThat(update.getStatus()).isZero();
        assertThat(update.getCumulativeCount()).isEqualByComparingTo("5");
        assertThat(update.getCumulativeAmount()).isEqualByComparingTo("33.90");
        assertThat(update.getLastPurchaseDate()).isEqualTo(LocalDate.of(2026, 11, 21));
    }

    @Test
    void approveWriteBack_disabledManualCatalog_doesNotEnable() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setSourceType("MANUAL")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO);
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.applyOrderApproveWriteBack(10L, new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"),
                new BigDecimal("5"), new BigDecimal("33.90"), LocalDate.of(2026, 11, 21));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isNull();
    }

    @Test
    void approveWriteBack_disabledOrderAutoWithPurchaseDate_doesNotEnable() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ZERO)
                .setCumulativeAmount(BigDecimal.ZERO)
                .setLastPurchaseDate(LocalDate.of(2026, 11, 1));
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.applyOrderApproveWriteBack(10L, new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"),
                new BigDecimal("5"), new BigDecimal("33.90"), LocalDate.of(2026, 11, 21));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isNull();
    }

    @Test
    void approveWriteBack_disabledOrderAutoWithCumulativeHistory_doesNotEnable() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setSourceType("ORDER_AUTO")
                .setStatus(1)
                .setCumulativeCount(BigDecimal.ONE)
                .setCumulativeAmount(new BigDecimal("10"));
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.applyOrderApproveWriteBack(10L, new BigDecimal("6.00"),
                ErpInvoiceTypeEnum.SPECIAL.getType(), new BigDecimal("13"),
                new BigDecimal("5"), new BigDecimal("33.90"), LocalDate.of(2026, 11, 21));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isNull();
    }

    @Test
    void rollbackWriteBack_floorsAtZero() {
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(10L)
                .setCumulativeCount(new BigDecimal("2"))
                .setCumulativeAmount(new BigDecimal("10"));
        when(purchaseCatalogMapper.selectByIdForUpdate(10L)).thenReturn(catalog);

        catalogService.rollbackOrderApproveWriteBack(10L, new BigDecimal("5"), new BigDecimal("30"));

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCumulativeCount()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getCumulativeAmount()).isEqualByComparingTo("0");
        // 不回滚参考价
        assertThat(captor.getValue().getRefUnitPrice()).isNull();
    }

    @Test
    void create_customMaterialCategory_succeeds() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_CATALOG_NO_PREFIX)).thenReturn("CGQD0002");
        when(purchaseCatalogMapper.insert(any(ErpPurchaseCatalogDO.class))).thenAnswer(invocation -> {
            ErpPurchaseCatalogDO catalog = invocation.getArgument(0);
            catalog.setId(101L);
            return 1;
        });
        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setName("防锈漆").setUnit("桶").setSupplierId(1L)
                .setCategory("CUSTOM_DICT_CAT");

        Long id = catalogService.createPurchaseCatalog(reqVO);

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).insert(captor.capture());
        assertThat(id).isEqualTo(101L);
        assertThat(captor.getValue().getCategory()).isEqualTo("CUSTOM_DICT_CAT");
    }

    @Test
    void create_categoryTooLong_throws() {
        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setName("焊条").setUnit("kg").setSupplierId(1L)
                .setCategory("CATEGORY_NAME_EXCEEDS_THIRTY_TWO_CHARS");

        assertThatThrownBy(() -> catalogService.createPurchaseCatalog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_CATEGORY_INVALID.getCode());
        verify(purchaseCatalogMapper, never()).insert((ErpPurchaseCatalogDO) any());
    }

    @Test
    void update_blankInvoiceType_retainsOldInvoiceType() {
        ErpPurchaseCatalogDO old = new ErpPurchaseCatalogDO().setId(10L)
                .setSupplierId(1L).setName("焊条").setSpec("").setUnit("kg")
                .setDefaultInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        when(purchaseCatalogMapper.selectById(10L)).thenReturn(old);

        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setId(10L).setSupplierId(1L).setName("焊条").setUnit("kg")
                .setCategory("WELDING_CONSUMABLE")
                .setDefaultInvoiceType("  ");

        catalogService.updatePurchaseCatalog(reqVO);

        ArgumentCaptor<ErpPurchaseCatalogDO> captor = ArgumentCaptor.forClass(ErpPurchaseCatalogDO.class);
        verify(purchaseCatalogMapper).updateById(captor.capture());
        assertThat(captor.getValue().getDefaultInvoiceType())
                .isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(captor.getValue().getCategory()).isEqualTo("WELDING_CONSUMABLE");
    }

    @Test
    void update_categoryTooLong_throws() {
        when(purchaseCatalogMapper.selectById(10L)).thenReturn(new ErpPurchaseCatalogDO().setId(10L));
        ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO()
                .setId(10L).setSupplierId(1L).setName("焊条").setUnit("kg")
                .setCategory("CATEGORY_NAME_EXCEEDS_THIRTY_TWO_CHARS");

        assertThatThrownBy(() -> catalogService.updatePurchaseCatalog(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_CATEGORY_INVALID.getCode());
        verify(purchaseCatalogMapper, never()).updateById((ErpPurchaseCatalogDO) any());
    }

    @Test
    void listBySupplierId_delegatesToMapper() {
        ErpPurchaseCatalogDO item = new ErpPurchaseCatalogDO().setId(11L).setSupplierId(5L);
        when(purchaseCatalogMapper.selectListBySupplierId(5L, null)).thenReturn(List.of(item));

        List<ErpPurchaseCatalogDO> result = catalogService.getPurchaseCatalogListBySupplierId(5L, null);

        assertThat(result).containsExactly(item);
        assertThat(catalogService.getPurchaseCatalogListBySupplierId(null, null)).isEmpty();
    }

}
