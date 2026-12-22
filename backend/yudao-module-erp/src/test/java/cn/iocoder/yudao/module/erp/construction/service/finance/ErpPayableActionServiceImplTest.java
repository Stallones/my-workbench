package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_FAIL_PENDING_PAYMENT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_REASON_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_SOURCE_NOT_SUPPORTED;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpPayableActionServiceImplTest {

    @InjectMocks
    private ErpPayableActionServiceImpl payableActionService;

    @Mock
    private PaymentReservationQuery paymentReservationQuery;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpMealRecordService mealRecordService;
    @Mock
    private ErpPayrollService payrollService;
    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMachineSettlementService machineSettlementService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseReturnService purchaseReturnService;

    @Test
    void returnPayable_dispatchesAllSupportedSourceTypes() {
        payableActionService.returnPayable(req(DocumentBizTypeConstants.REIMBURSE, 1L, " 凭证有误 "));
        verify(reimburseService).returnReimburse(1L, "凭证有误");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.MEAL_SETTLEMENT, 2L, "人数核对有误"));
        verify(mealRecordService).returnMealSettlement(2L, "人数核对有误");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.MEAL_RECORD, 3L, "历史单据修正"));
        verify(mealRecordService).unconfirmMealRecord(3L, "历史单据修正");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.PAYROLL, 4L, "工时复核不通过"));
        verify(payrollService).returnPayroll(4L, "工时复核不通过");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.MACHINE_SHIFT, 5L, "台班金额有误"));
        verify(machineShiftService).unconfirmShift(5L, "台班金额有误");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.MACHINE_SETTLEMENT, 6L, "月结需重核"));
        verify(machineSettlementService).voidSettlement(6L, "月结需重核");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.PURCHASE_IN, 7L, "单价待重确认"));
        verify(purchaseInService).returnPurchaseInFromPayable(7L, "单价待重确认");

        payableActionService.returnPayable(req(DocumentBizTypeConstants.PURCHASE_RETURN, 8L, "退货数量有误"));
        verify(purchaseReturnService).returnPurchaseReturnFromPayable(8L, "退货数量有误");
    }

    @Test
    void returnPayable_blankReason_throws() {
        assertThatThrownBy(() -> payableActionService.returnPayable(
                req(DocumentBizTypeConstants.REIMBURSE, 1L, "   ")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYABLE_RETURN_REASON_REQUIRED.getCode());
        verifyNoInteractions(paymentReservationQuery, reimburseService);
    }

    @Test
    void returnPayable_pendingPayment_throws() {
        when(paymentReservationQuery.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).thenReturn(true);
        assertThatThrownBy(() -> payableActionService.returnPayable(
                req(DocumentBizTypeConstants.REIMBURSE, 1L, "退回")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYABLE_RETURN_FAIL_PENDING_PAYMENT.getCode());
        verifyNoInteractions(reimburseService);
    }

    @Test
    void returnPayable_unsupportedSourceType_throws() {
        assertThatThrownBy(() -> payableActionService.returnPayable(
                req("UNKNOWN", 1L, "退回")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYABLE_RETURN_SOURCE_NOT_SUPPORTED.getCode());
    }

    private static PayableReturnReqVO req(String sourceType, Long sourceId, String reason) {
        PayableReturnReqVO reqVO = new PayableReturnReqVO();
        reqVO.setSourceType(sourceType);
        reqVO.setSourceId(sourceId);
        reqVO.setReturnReason(reason);
        return reqVO;
    }

}
