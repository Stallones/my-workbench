package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_FAIL_RECEIVED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_FAIL_SOURCE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.RECEIVABLE_RETURN_REASON_REQUIRED;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpReceivableActionServiceImplTest {

    @InjectMocks
    private ErpReceivableActionServiceImpl receivableActionService;

    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpMeasurementService measurementService;
    @Mock
    private ErpDocumentEventService documentEventService;

    @Test
    void returnReceivable_measurementSource_delegatesWithoutLockingReceivableFirst() {
        ErpFinReceivableDO receivable = new ErpFinReceivableDO();
        receivable.setId(10L);
        receivable.setSourceType(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType());
        receivable.setSourceId(20L);
        receivable.setStatus(ReceivableStatusEnum.PENDING.getStatus());
        receivable.setReceivedAmount(BigDecimal.ZERO);
        when(receivableMapper.selectById(10L)).thenReturn(receivable);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(10L)).thenReturn(0L);

        receivableActionService.returnReceivable(req(10L, " 产值需复核 "));

        verify(receivableMapper, never()).selectByIdForUpdate(10L);
        verify(measurementService).returnMeasurement(20L, "产值需复核");
        verify(documentEventService).record(DocumentBizTypeConstants.RECEIVABLE, 10L, "RETURN",
                ReceivableStatusEnum.PENDING.getStatus(), null, null, "产值需复核", null);
    }

    @Test
    void returnReceivable_manualSource_throws() {
        ErpFinReceivableDO receivable = new ErpFinReceivableDO();
        receivable.setId(10L);
        receivable.setSourceType(ReceivableSourceTypeEnum.OTHER.getSourceType());
        receivable.setStatus(ReceivableStatusEnum.PENDING.getStatus());
        when(receivableMapper.selectById(10L)).thenReturn(receivable);

        assertThatThrownBy(() -> receivableActionService.returnReceivable(req(10L, "退回")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_RETURN_FAIL_SOURCE.getCode());
        verifyNoInteractions(measurementService);
    }

    @Test
    void returnReceivable_receivedOrAllocated_throws() {
        ErpFinReceivableDO receivable = new ErpFinReceivableDO();
        receivable.setId(10L);
        receivable.setSourceType(ReceivableSourceTypeEnum.MEASUREMENT.getSourceType());
        receivable.setSourceId(20L);
        receivable.setStatus(ReceivableStatusEnum.PENDING.getStatus());
        receivable.setReceivedAmount(BigDecimal.ZERO);
        when(receivableMapper.selectById(10L)).thenReturn(receivable);
        when(receiptAllocationMapper.selectCountActiveByReceivableId(10L)).thenReturn(1L);

        assertThatThrownBy(() -> receivableActionService.returnReceivable(req(10L, "退回")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_RETURN_FAIL_RECEIVED.getCode());
        verifyNoInteractions(measurementService);
    }

    @Test
    void returnReceivable_blankReason_throws() {
        assertThatThrownBy(() -> receivableActionService.returnReceivable(req(10L, "   ")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RECEIVABLE_RETURN_REASON_REQUIRED.getCode());
        verifyNoInteractions(receivableMapper, measurementService);
    }

    private static ReceivableReturnReqVO req(Long id, String reason) {
        ReceivableReturnReqVO reqVO = new ReceivableReturnReqVO();
        reqVO.setId(id);
        reqVO.setReturnReason(reason);
        return reqVO;
    }

}
