package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockLedgerRecordRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpStockLedgerControllerTest {

    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;

    @InjectMocks
    private ErpStockLedgerController controller;

    @Test
    void getRecordPage_overridesStoredNamesWithCurrentArchiveData() {
        ErpStockLedgerRecordPageReqVO reqVO = new ErpStockLedgerRecordPageReqVO();
        when(stockLedgerService.getRecordPage(reqVO)).thenReturn(new PageResult<>(List.of(
                record(1L, "PRICING", 11L, "OLD-P", "旧计价"),
                record(2L, "CATALOG", 22L, "OLD-C", "旧物料"),
                record(3L, "BOQ_LEGACY", 33L, "OLD-B", "旧清单")), 3L));
        when(archiveLookupMapper.selectPricingItemsIncludingDeleted(anyCollection()))
                .thenReturn(List.of(item(11L, "P-NEW", "新计价")));
        when(archiveLookupMapper.selectPurchaseCatalogsIncludingDeleted(anyCollection()))
                .thenReturn(List.of(item(22L, "C-NEW", "新物料")));
        when(archiveLookupMapper.selectBoqItemsIncludingDeleted(anyCollection()))
                .thenReturn(List.of(item(33L, "B-NEW", "新清单")));

        CommonResult<PageResult<ErpStockLedgerRecordRespVO>> result =
                controller.getRecordPage(reqVO);

        assertThat(result.getData().getList())
                .extracting(ErpStockLedgerRecordRespVO::getItemCode)
                .containsExactly("P-NEW", "C-NEW", "B-NEW");
        assertThat(result.getData().getList())
                .extracting(ErpStockLedgerRecordRespVO::getItemName)
                .containsExactly("新计价", "新物料", "新清单");
    }

    @Test
    void getRecordPage_populatesTruckNoAndRemarkOnlyForInboundRecords() {
        ErpStockLedgerRecordPageReqVO reqVO = new ErpStockLedgerRecordPageReqVO();
        ErpStockRecordDO inbound = record(1L, "PRICING", 11L, "P-1", "钢管");
        inbound.setBizType(90);
        inbound.setBatchId(101L);
        ErpStockRecordDO consume = record(2L, "PRICING", 11L, "P-1", "钢管");
        consume.setBizType(140);
        consume.setBatchId(101L);
        ErpStockRecordDO ownerReturn = record(3L, "PRICING", 11L, "P-1", "钢管");
        ownerReturn.setBizType(110);
        ownerReturn.setBatchId(101L);

        when(stockLedgerService.getRecordPage(reqVO))
                .thenReturn(new PageResult<>(List.of(inbound, consume, ownerReturn), 3L));
        when(archiveLookupMapper.selectPricingItemsIncludingDeleted(anyCollection()))
                .thenReturn(List.of(item(11L, "P-1", "钢管")));
        ErpStockBatchDO batch = new ErpStockBatchDO();
        batch.setId(101L);
        batch.setTruckNo("鄂A-12345");
        batch.setRemark("夜班到货");
        when(stockLedgerService.getBatchList(anyCollection())).thenReturn(List.of(batch));

        CommonResult<PageResult<ErpStockLedgerRecordRespVO>> result =
                controller.getRecordPage(reqVO);

        assertThat(result.getData().getList()).hasSize(3);
        ErpStockLedgerRecordRespVO inResp = result.getData().getList().get(0);
        ErpStockLedgerRecordRespVO consumeResp = result.getData().getList().get(1);
        ErpStockLedgerRecordRespVO returnResp = result.getData().getList().get(2);

        assertThat(inResp.getTruckNo()).isEqualTo("鄂A-12345");
        assertThat(inResp.getRemark()).isEqualTo("夜班到货");
        assertThat(consumeResp.getTruckNo()).isNull();
        assertThat(consumeResp.getRemark()).isNull();
        assertThat(returnResp.getTruckNo()).isNull();
        assertThat(returnResp.getRemark()).isNull();
    }

    private static ErpStockRecordDO record(Long id, String source, Long itemId,
                                           String itemCode, String itemName) {
        return ErpStockRecordDO.builder()
                .id(id)
                .itemSource(source)
                .itemId(itemId)
                .itemCode(itemCode)
                .itemName(itemName)
                .build();
    }

    private static ErpArchiveLookupMapper.ArchiveItemRow item(Long id, String code, String name) {
        ErpArchiveLookupMapper.ArchiveItemRow item =
                new ErpArchiveLookupMapper.ArchiveItemRow();
        item.setId(id);
        item.setCode(code);
        item.setName(name);
        item.setDeleted(0);
        return item;
    }

}
