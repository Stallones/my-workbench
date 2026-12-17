package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_EXCEED_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_NEGATIVE_NOT_ALLOWED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_SUPPLIER_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_APPROVED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.SOURCE_GROUP_PURCHASE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.UNASSIGNED_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.projectIdSet;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveAllocationProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 采购入库应付源单生命周期实现
 */
@Component
@Order(10)
public class PurchaseInPayableSource implements PayableSource {

    private final ErpPurchaseInMapper purchaseInMapper;
    private final ReimbursePurchaseAdvanceService purchaseAdvanceService;
    private final PaymentAllocationWriter allocationWriter;

    public PurchaseInPayableSource(
            ErpPurchaseInMapper purchaseInMapper,
            ReimbursePurchaseAdvanceService purchaseAdvanceService,
            PaymentAllocationWriter allocationWriter) {
        this.purchaseInMapper = purchaseInMapper;
        this.purchaseAdvanceService = purchaseAdvanceService;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.PURCHASE_IN.getBizType();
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
    public boolean isPayableLedgerSource() {
        return true;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectById(bizId);
        if (purchaseIn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, bizType(), bizId);
        }
        if (!Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, bizType(), bizId);
        }
        if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                scale(purchaseIn.getTotalPrice()),
                scale(purchaseIn.getPaymentPrice()),
                purchaseIn.getProjectId(),
                purchaseIn.getNo(),
                purchaseIn.getSupplierId(),
                projectIdSet(purchaseIn.getProjectId()));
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
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseIn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseIn.getStatus(), ErpAuditStatus.APPROVE.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_APPROVED, item.getBizType(), item.getBizId());
        }
        if (!Objects.equals(purchaseIn.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_PURCHASE_SUPPLIER_MISMATCH, item.getBizType(), item.getBizId());
        }
        // 私户垫付采购只能通过报销管理核销回写，禁止再对供应商重复付款
        if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, item.getBizType(), item.getBizId());
        }
        BigDecimal amount = scale(item.getAmount());
        if (amount.signum() <= 0) {
            throw exception(PAYMENT_ITEM_NEGATIVE_NOT_ALLOWED, item.getBizType(), item.getBizId());
        }
        BigDecimal totalAmount = scale(purchaseIn.getTotalPrice());
        BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
        BigDecimal remaining = totalAmount.subtract(paidAmount);
        if (amount.compareTo(remaining) > 0) {
            throw exception(PAYMENT_ITEM_EXCEED_PAYABLE, amount, remaining);
        }
        item.setPayableAmount(totalAmount);
        item.setPaidAmount(paidAmount);
        item.setProjectId(purchaseIn.getProjectId());
        item.setBizNo(purchaseIn.getNo());
        purchaseInMapper.updateById(new ErpPurchaseInDO().setId(purchaseIn.getId())
                .setPaymentPrice(paidAmount.add(amount)));
        allocationWriter.writeExactAllocation(payment, item,
                resolveAllocationProject(purchaseIn.getProjectId(), payment));
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpPurchaseInDO purchaseIn = purchaseInMapper.selectByIdForUpdate(item.getBizId());
        if (purchaseIn == null) {
            throw exception(PAYMENT_SOURCE_INVALID, item.getBizType(), item.getBizId());
        }
        BigDecimal paidAmount = scale(purchaseIn.getPaymentPrice());
        BigDecimal amount = scale(item.getAmount()).abs();
        if (paidAmount.compareTo(amount) < 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, item.getId());
        }
        purchaseInMapper.updateById(new ErpPurchaseInDO().setId(purchaseIn.getId())
                .setPaymentPrice(paidAmount.subtract(amount)));
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        Map<Long, BigDecimal> pendingPurchaseTransfers = purchaseAdvanceService.resolvePendingTransfers(null);
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectList(
                new LambdaQueryWrapperX<ErpPurchaseInDO>()
                        .eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .eqIfPresent(ErpPurchaseInDO::getProjectId, projectId)
                        .orderByDesc(ErpPurchaseInDO::getId));
        return purchaseIns.stream().map(purchaseIn -> {
            // 已审批未结清的报销会转移部分供应商应付；已结清部分已体现在 payment_price 中
            BigDecimal pendingTransfer = pendingPurchaseTransfers.getOrDefault(purchaseIn.getId(), zero());
            PayableRespVO row = buildPayableRow(
                    bizType(), "采购入库", purchaseIn.getId(), purchaseIn.getNo(),
                    purchaseIn.getArrivalDate() != null ? purchaseIn.getArrivalDate()
                            : (purchaseIn.getInTime() != null ? purchaseIn.getInTime().toLocalDate() : null),
                    purchaseIn.getProjectId(), UNASSIGNED_PROJECT_NAME,
                    PayeeTypeEnum.SUPPLIER.getType(), purchaseIn.getSupplierId(),
                    scale(purchaseIn.getTotalPrice()),
                    scale(purchaseIn.getPaymentPrice()).add(pendingTransfer), false);
            row.setSettlementMode(purchaseIn.getSettlementMode());
            row.setAdvancePayerName(purchaseIn.getAdvancePayerName());
            // 私户垫付：供应商已由个人垫付，未结清部分由报销管理核销，应付台账单独标注
            if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
                row.setSourceTypeName("采购入库（私户垫付）");
                if (row.getUnpaidAmount() != null && row.getUnpaidAmount().signum() > 0) {
                    row.setStatusName("待私户报销");
                }
            }
            return row;
        }).toList();
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpPurchaseInDO> purchaseIns = purchaseInMapper.selectList(
                new LambdaQueryWrapper<ErpPurchaseInDO>()
                        .eq(ErpPurchaseInDO::getStatus, ErpAuditStatus.APPROVE.getStatus())
                        .in(ErpPurchaseInDO::getProjectId, projectIds));
        if (CollUtil.isEmpty(purchaseIns)) {
            return;
        }
        Map<Long, BigDecimal> pendingPurchaseTransfers = purchaseAdvanceService.resolvePendingTransfers(null);
        for (ErpPurchaseInDO purchaseIn : purchaseIns) {
            // 与 getSummary 同口径：私户垫付的实际应付由报销行承担，采购入库侧不再计入
            if (PurchaseSettlementModeEnum.isPrivateAdvance(purchaseIn.getSettlementMode())) {
                continue;
            }
            BigDecimal unpaid = scale(purchaseIn.getTotalPrice())
                    .subtract(scale(purchaseIn.getPaymentPrice()))
                    .subtract(pendingPurchaseTransfers.getOrDefault(purchaseIn.getId(), zero()))
                    .max(BigDecimal.ZERO);
            addAmount(amountsByProject, purchaseIn.getProjectId(), unpaid);
        }
    }

}
