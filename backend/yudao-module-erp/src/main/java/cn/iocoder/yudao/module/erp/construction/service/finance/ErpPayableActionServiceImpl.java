package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_FAIL_PENDING_PAYMENT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_REASON_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_SOURCE_NOT_SUPPORTED;

/**
 * 统一应付台账动作 Service 实现类：收口所有进入应付台账的源单退回权。
 */
@Service
@Validated
public class ErpPayableActionServiceImpl implements ErpPayableActionService {

    @Resource
    private PaymentReservationQuery paymentReservationQuery;
    @Resource
    private ErpFinReimburseService reimburseService;
    @Resource
    private ErpMealRecordService mealRecordService;
    @Resource
    private ErpPayrollService payrollService;
    @Resource
    private ErpMachineShiftService machineShiftService;
    @Resource
    private ErpMachineSettlementService machineSettlementService;
    @Resource
    private ErpPurchaseInService purchaseInService;
    @Resource
    private ErpPurchaseReturnService purchaseReturnService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnPayable(PayableReturnReqVO reqVO) {
        String sourceType = StrUtil.trimToEmpty(reqVO.getSourceType());
        String returnReason = StrUtil.trimToNull(reqVO.getReturnReason());
        if (returnReason == null) {
            throw exception(PAYABLE_RETURN_REASON_REQUIRED);
        }
        Long sourceId = reqVO.getSourceId();
        if (paymentReservationQuery.hasPendingPayment(sourceType, sourceId)) {
            throw exception(PAYABLE_RETURN_FAIL_PENDING_PAYMENT);
        }
        switch (sourceType) {
            case DocumentBizTypeConstants.REIMBURSE ->
                    reimburseService.returnReimburse(sourceId, returnReason);
            case DocumentBizTypeConstants.MEAL_SETTLEMENT ->
                    mealRecordService.returnMealSettlement(sourceId, returnReason);
            case DocumentBizTypeConstants.MEAL_RECORD ->
                    mealRecordService.unconfirmMealRecord(sourceId, returnReason);
            case DocumentBizTypeConstants.PAYROLL ->
                    payrollService.returnPayroll(sourceId, returnReason);
            case DocumentBizTypeConstants.MACHINE_SHIFT ->
                    machineShiftService.unconfirmShift(sourceId, returnReason);
            case DocumentBizTypeConstants.MACHINE_SETTLEMENT ->
                    machineSettlementService.voidSettlement(sourceId, returnReason);
            case DocumentBizTypeConstants.PURCHASE_IN ->
                    purchaseInService.returnPurchaseInFromPayable(sourceId, returnReason);
            case DocumentBizTypeConstants.PURCHASE_RETURN ->
                    purchaseReturnService.returnPurchaseReturnFromPayable(sourceId, returnReason);
            default -> throw exception(PAYABLE_RETURN_SOURCE_NOT_SUPPORTED, sourceType);
        }
    }

}
