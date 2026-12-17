package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_PAYEE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.SOURCE_GROUP_MACHINE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.UNASSIGNED_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.projectIdSet;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;

/**
 * 机械台班应付源单生命周期实现
 */
@Component
@Order(60)
public class MachineShiftPayableSource implements PayableSource {

    private final ErpMachineShiftService machineShiftService;
    private final ErpMachineShiftMapper machineShiftMapper;
    private final PaymentAllocationWriter allocationWriter;

    public MachineShiftPayableSource(
            ErpMachineShiftService machineShiftService,
            ErpMachineShiftMapper machineShiftMapper,
            PaymentAllocationWriter allocationWriter) {
        this.machineShiftService = machineShiftService;
        this.machineShiftMapper = machineShiftMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.MACHINE_SHIFT.getBizType();
    }

    @Override
    public String sourceGroup() {
        return SOURCE_GROUP_MACHINE;
    }

    @Override
    public boolean requiresSourceBizId() {
        return true;
    }

    @Override
    public boolean isPayableLedgerSource() {
        return true;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        // 台班确认即进应付，不再经过机械月结
        ErpMachineShiftDO shift = machineShiftService.getShiftForUpdate(bizId);
        if (!MachineShiftStatusEnum.CONFIRMED.getStatus().equals(shift.getStatus())
                || shift.getSettlementId() != null) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        BigDecimal payableAmount = scale(shift.getAmount());
        BigDecimal paidAmount = scale(shift.getPaidAmount());
        if (payableAmount.subtract(paidAmount).signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                payableAmount,
                paidAmount,
                shift.getProjectId(),
                shift.getNo(),
                shift.getSupplierId(),
                projectIdSet(shift.getProjectId()));
    }

    @Override
    public void validatePayeeOnDraft(PaymentSaveReqVO reqVO, PaymentItemSaveReqVO reqItem,
                                     PayableSourceSnapshot snapshot) {
        if (!Objects.equals(snapshot.supplierId(), reqVO.getPayeeId())) {
            throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
        }
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpMachineShiftDO shift = machineShiftService.getShiftForUpdate(item.getBizId());
        if (!PayeeTypeEnum.SUPPLIER.getType().equals(payment.getPayeeType())
                || !Objects.equals(shift.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
        }
        item.setPayableAmount(scale(shift.getAmount()));
        item.setPaidAmount(scale(shift.getPaidAmount()));
        item.setProjectId(shift.getProjectId());
        item.setBizNo(shift.getNo());
        machineShiftService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        allocationWriter.writeExactAllocation(payment, item, shift.getProjectId());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        machineShiftService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        return machineShiftMapper.selectPayableList(projectId).stream()
                .map(shift -> buildPayableRow(
                        bizType(), "机械台班", shift.getId(), shift.getNo(),
                        shift.getWorkDate(), shift.getProjectId(), UNASSIGNED_PROJECT_NAME,
                        PayeeTypeEnum.SUPPLIER.getType(), shift.getSupplierId(),
                        scale(shift.getAmount()), scale(shift.getPaidAmount()), false))
                .toList();
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpMachineShiftDO> shifts = machineShiftMapper.selectList(
                new LambdaQueryWrapper<ErpMachineShiftDO>()
                        .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                        .isNull(ErpMachineShiftDO::getSettlementId)
                        .in(ErpMachineShiftDO::getProjectId, projectIds));
        for (ErpMachineShiftDO shift : shifts) {
            addAmount(amountsByProject, shift.getProjectId(),
                    scale(shift.getAmount()).subtract(scale(shift.getPaidAmount())));
        }
    }

}
