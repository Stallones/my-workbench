package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_RETURN_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_SUPPLIER_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_APPROVED;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.SOURCE_GROUP_PURCHASE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.UNASSIGNED_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.projectIdSet;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveAllocationProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;

/**
 * 采购退货负向应付源单生命周期实现
 */
@Component
@Order(20)
public class PurchaseReturnPayableSource implements PayableSource {

    private final ErpPurchaseReturnMapper purchaseReturnMapper;
    private final PaymentAllocationWriter allocationWriter;

    public PurchaseReturnPayableSource(
            ErpPurchaseReturnMapper purchaseReturnMapper,
            PaymentAllocationWriter allocationWriter) {
        this.purchaseReturnMapper = purchaseReturnMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.PURCHASE_RETURN.getBizType();
    }

    @Override
    public String sourceGroup() {
        return SOURCE_GROUP_PURCHASE;
    }

    @Override
    public boolean requiresSourceBizId() {
        return true;
    }

    @Override
    public boolean allowsNegativeAmount() {
        return true;
    }

    @Override
    public boolean isPayableLedgerSource() {
        return true;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectById(bizId);
        if (purchaseReturn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, bizType(), bizId);
        }
        if (!Objects.equals(purchaseReturn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, bizType(), bizId);
        }
        // 退货应付快照按正数记录，明细金额为负
        return new PayableSourceSnapshot(
                scale(purchaseReturn.getTotalPrice()),
                scale(purchaseReturn.getRefundPrice()),
                purchaseReturn.getProjectId(),
                purchaseReturn.getNo(),
                purchaseReturn.getSupplierId(),
                projectIdSet(purchaseReturn.getProjectId()));
    }

    @Override
    public void validatePayeeOnDraft(PaymentSaveReqVO reqVO, PaymentItemSaveReqVO reqItem,
                                     PayableSourceSnapshot snapshot) {
        if (!Objects.equals(snapshot.supplierId(), reqVO.getPayeeId())) {
            throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH, bizType(), reqItem.getBizId());
        }
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseReturn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseReturn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseReturn.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH, item.getBizType(), item.getBizId());
        }
        BigDecimal amount = scale(item.getAmount());
        BigDecimal refundable = scale(purchaseReturn.getTotalPrice())
                .subtract(scale(purchaseReturn.getRefundPrice()));
        if (amount.signum() >= 0 || amount.abs().compareTo(refundable) > 0) {
            throw exception(PAYMENT_ITEM_RETURN_AMOUNT_INVALID, refundable);
        }
        item.setPayableAmount(scale(purchaseReturn.getTotalPrice()));
        item.setPaidAmount(scale(purchaseReturn.getRefundPrice()));
        item.setProjectId(purchaseReturn.getProjectId());
        item.setBizNo(purchaseReturn.getNo());
        purchaseReturnMapper.updateById(new ErpPurchaseReturnDO().setId(purchaseReturn.getId())
                .setRefundPrice(scale(purchaseReturn.getRefundPrice()).add(amount.abs())));
        allocationWriter.writeExactAllocation(payment, item,
                resolveAllocationProject(purchaseReturn.getProjectId(), payment));
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpPurchaseReturnDO purchaseReturn = purchaseReturnMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseReturn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        BigDecimal refundPrice = scale(purchaseReturn.getRefundPrice());
        BigDecimal amount = scale(item.getAmount()).abs();
        if (refundPrice.compareTo(amount) < 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, item.getId());
        }
        purchaseReturnMapper.updateById(new ErpPurchaseReturnDO().setId(purchaseReturn.getId())
                .setRefundPrice(refundPrice.subtract(amount)));
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectList(
                new LambdaQueryWrapperX<ErpPurchaseReturnDO>()
                        .eq(ErpPurchaseReturnDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .eqIfPresent(ErpPurchaseReturnDO::getProjectId, projectId)
                        .orderByDesc(ErpPurchaseReturnDO::getId));
        return purchaseReturns.stream().map(purchaseReturn -> buildPayableRow(
                bizType(), "采购退货", purchaseReturn.getId(), purchaseReturn.getNo(),
                purchaseReturn.getReturnTime() != null ? purchaseReturn.getReturnTime().toLocalDate() : null,
                purchaseReturn.getProjectId(), UNASSIGNED_PROJECT_NAME,
                PayeeTypeEnum.SUPPLIER.getType(), purchaseReturn.getSupplierId(),
                scale(purchaseReturn.getTotalPrice()).negate(),
                scale(purchaseReturn.getRefundPrice()).negate(), false)).toList();
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpPurchaseReturnDO> purchaseReturns = purchaseReturnMapper.selectList(
                new LambdaQueryWrapper<ErpPurchaseReturnDO>()
                        .eq(ErpPurchaseReturnDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .in(ErpPurchaseReturnDO::getProjectId, projectIds));
        for (ErpPurchaseReturnDO purchaseReturn : purchaseReturns) {
            addAmount(amountsByProject, purchaseReturn.getProjectId(),
                    scale(purchaseReturn.getRefundPrice()).subtract(scale(purchaseReturn.getTotalPrice())));
        }
    }

}
