package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpConstructionLogMaterialMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSceneEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpOwnerSuppliedInServiceImplTest {

    @InjectMocks
    private ErpOwnerSuppliedInServiceImpl service;

    @Mock
    private ErpStockInMapper stockInMapper;
    @Mock
    private ErpStockInItemMapper stockInItemMapper;
    @Mock
    private ErpConstructionLogMaterialMapper constructionLogMaterialMapper;

    @Test
    void deleteOwnerSuppliedIn_deletesItemsBeforeHeader() {
        ErpStockInDO doc = new ErpStockInDO()
                .setId(10L)
                .setNo("JG20261222000001")
                .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                .setStatus(ErpAuditStatus.PROCESS.getStatus());
        ErpStockInItemDO item = new ErpStockInItemDO().setId(101L).setInId(10L);

        when(stockInMapper.selectByIds(List.of(10L))).thenReturn(List.of(doc));
        when(constructionLogMaterialMapper.selectCountBySourceStockInId(10L)).thenReturn(0L);
        when(stockInItemMapper.selectListByInId(10L)).thenReturn(List.of(item));
        when(constructionLogMaterialMapper.selectCountBySourceStockInItemIds(List.of(101L))).thenReturn(0L);

        service.deleteOwnerSuppliedIn(List.of(10L));

        InOrder order = inOrder(stockInItemMapper, stockInMapper);
        order.verify(stockInItemMapper).deleteByInId(10L);
        order.verify(stockInMapper).deleteById(10L);
    }

    @Test
    void deleteOwnerSuppliedIn_throwsBusinessExceptionWhenReferencedByConstructionLog() {
        ErpStockInDO doc = new ErpStockInDO()
                .setId(10L)
                .setNo("JG20261222000001")
                .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                .setStatus(ErpAuditStatus.PROCESS.getStatus());

        when(stockInMapper.selectByIds(List.of(10L))).thenReturn(List.of(doc));
        when(constructionLogMaterialMapper.selectCountBySourceStockInId(10L)).thenReturn(1L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.deleteOwnerSuppliedIn(List.of(10L)));
        assertEquals(STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG.getCode(), ex.getCode());
        verify(stockInItemMapper, never()).deleteByInId(10L);
        verify(stockInMapper, never()).deleteById(10L);
    }

    @Test
    void deleteOwnerSuppliedIn_throwsBusinessExceptionWhenItemReferencedByConstructionLog() {
        ErpStockInDO doc = new ErpStockInDO()
                .setId(10L)
                .setNo("JG20261222000001")
                .setScene(ErpStockSceneEnum.OWNER_SUPPLIED.getScene())
                .setStatus(ErpAuditStatus.PROCESS.getStatus());
        ErpStockInItemDO item = new ErpStockInItemDO().setId(101L).setInId(10L);

        when(stockInMapper.selectByIds(List.of(10L))).thenReturn(List.of(doc));
        when(constructionLogMaterialMapper.selectCountBySourceStockInId(10L)).thenReturn(0L);
        when(stockInItemMapper.selectListByInId(10L)).thenReturn(List.of(item));
        when(constructionLogMaterialMapper.selectCountBySourceStockInItemIds(List.of(101L))).thenReturn(1L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.deleteOwnerSuppliedIn(List.of(10L)));
        assertEquals(STOCK_IN_DELETE_FAIL_USED_BY_CONSTRUCTION_LOG.getCode(), ex.getCode());
        verify(stockInItemMapper, never()).deleteByInId(10L);
        verify(stockInMapper, never()).deleteById(10L);
    }

}
