package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.SOURCE_GROUP_MEAL;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.UNASSIGNED_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.projectIdSet;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;

/**
 * 餐费汇总应付单生命周期实现
 */
@Component
@Order(68)
public class MealSettlementPayableSource implements PayableSource {

    private final ErpMealRecordService mealRecordService;
    private final ErpMealSettlementMapper mealSettlementMapper;
    private final PaymentAllocationWriter allocationWriter;

    public MealSettlementPayableSource(
            ErpMealRecordService mealRecordService,
            @Autowired(required = false) ErpMealSettlementMapper mealSettlementMapper,
            PaymentAllocationWriter allocationWriter) {
        this.mealRecordService = mealRecordService;
        this.mealSettlementMapper = mealSettlementMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.MEAL_SETTLEMENT.getBizType();
    }

    @Override
    public String sourceGroup() {
        return SOURCE_GROUP_MEAL;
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
        ErpMealSettlementDO settlement = mealRecordService.getMealSettlementForUpdate(bizId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(settlement.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        BigDecimal payableAmount = scale(settlement.getTotalAmount());
        BigDecimal paidAmount = scale(settlement.getPaidAmount());
        if (payableAmount.subtract(paidAmount).signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                payableAmount,
                paidAmount,
                settlement.getProjectId(),
                settlement.getNo(),
                null,
                projectIdSet(settlement.getProjectId()));
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpMealSettlementDO settlement = mealRecordService.getMealSettlementForUpdate(item.getBizId());
        item.setPayableAmount(scale(settlement.getTotalAmount()));
        item.setPaidAmount(scale(settlement.getPaidAmount()));
        item.setProjectId(settlement.getProjectId());
        item.setBizNo(settlement.getNo());
        mealRecordService.applySettlementPayment(item.getBizId(), item.getAmount(), payment.getId());
        allocationWriter.writeExactAllocation(payment, item, settlement.getProjectId());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        mealRecordService.reverseSettlementPayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        if (mealSettlementMapper == null) {
            return Collections.emptyList();
        }
        return mealSettlementMapper.selectPayableList(projectId).stream()
                .map(settlement -> {
                    PayableRespVO row = buildPayableRow(
                            bizType(), "餐费汇总", settlement.getId(), settlement.getNo(),
                            settlement.getEndDate(), settlement.getProjectId(), UNASSIGNED_PROJECT_NAME,
                            PayeeTypeEnum.OTHER.getType(), null,
                            scale(settlement.getTotalAmount()), scale(settlement.getPaidAmount()), false);
                    row.setSourceTypeName(buildSourceTypeName(settlement));
                    row.setPayeeName(StrUtil.blankToDefault(StrUtil.trimToNull(settlement.getPayeeName()), "餐费"));
                    return row;
                })
                .toList();
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        if (mealSettlementMapper == null) {
            return;
        }
        List<ErpMealSettlementDO> settlements = mealSettlementMapper.selectListConfirmedByProjectIds(projectIds);
        for (ErpMealSettlementDO settlement : settlements) {
            addAmount(amountsByProject, settlement.getProjectId(),
                    scale(settlement.getTotalAmount()).subtract(scale(settlement.getPaidAmount())));
        }
    }

    private static String buildSourceTypeName(ErpMealSettlementDO settlement) {
        String dateRange = Objects.equals(settlement.getStartDate(), settlement.getEndDate())
                ? String.valueOf(settlement.getStartDate())
                : settlement.getStartDate() + "~" + settlement.getEndDate();
        int mealCount = settlement.getMealCount() != null ? settlement.getMealCount() : 0;
        return "餐费汇总（" + dateRange + "，" + mealCount + "餐）";
    }

}
