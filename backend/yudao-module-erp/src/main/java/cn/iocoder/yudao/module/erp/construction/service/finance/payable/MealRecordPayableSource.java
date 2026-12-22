package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MealRecordStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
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
 * 餐费统计应付源单生命周期实现
 */
@Component
@Order(70)
public class MealRecordPayableSource implements PayableSource {

    private final ErpMealRecordService mealRecordService;
    private final ErpMealRecordMapper mealRecordMapper;
    private final PaymentAllocationWriter allocationWriter;

    public MealRecordPayableSource(
            ErpMealRecordService mealRecordService,
            @Autowired(required = false) ErpMealRecordMapper mealRecordMapper,
            PaymentAllocationWriter allocationWriter) {
        this.mealRecordService = mealRecordService;
        this.mealRecordMapper = mealRecordMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.MEAL_RECORD.getBizType();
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
        ErpMealRecordDO mealRecord = mealRecordService.getMealRecordForUpdate(bizId);
        if (!MealRecordStatusEnum.CONFIRMED.getStatus().equals(mealRecord.getStatus())
                || mealRecord.getSettlementId() != null) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        BigDecimal payableAmount = scale(mealRecord.getTotalAmount());
        BigDecimal paidAmount = scale(mealRecord.getPaidAmount());
        if (payableAmount.subtract(paidAmount).signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                payableAmount,
                paidAmount,
                mealRecord.getProjectId(),
                mealRecord.getNo(),
                null,
                projectIdSet(mealRecord.getProjectId()));
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpMealRecordDO mealRecord = mealRecordService.getMealRecordForUpdate(item.getBizId());
        item.setPayableAmount(scale(mealRecord.getTotalAmount()));
        item.setPaidAmount(scale(mealRecord.getPaidAmount()));
        item.setProjectId(mealRecord.getProjectId());
        item.setBizNo(mealRecord.getNo());
        mealRecordService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        allocationWriter.writeExactAllocation(payment, item, mealRecord.getProjectId());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        mealRecordService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        if (mealRecordMapper == null) {
            return Collections.emptyList();
        }
        return mealRecordMapper.selectPayableList(projectId).stream()
                .map(record -> {
                    PayableRespVO row = buildPayableRow(
                            bizType(), "餐费统计", record.getId(), record.getNo(),
                            record.getMealDate(), record.getProjectId(), UNASSIGNED_PROJECT_NAME,
                            PayeeTypeEnum.OTHER.getType(), null,
                            scale(record.getTotalAmount()), scale(record.getPaidAmount()), false);
                    row.setSourceTypeName("餐费统计（" + MealTypeEnum.getNameByType(record.getMealType()) + "）");
                    row.setPayeeName(StrUtil.blankToDefault(StrUtil.trimToNull(record.getPayeeName()), "餐费"));
                    return row;
                })
                .toList();
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        if (mealRecordMapper == null) {
            return;
        }
        List<ErpMealRecordDO> mealRecords = mealRecordMapper.selectListConfirmedByProjectIds(projectIds);
        for (ErpMealRecordDO mealRecord : mealRecords) {
            addAmount(amountsByProject, mealRecord.getProjectId(),
                    scale(mealRecord.getTotalAmount()).subtract(scale(mealRecord.getPaidAmount())));
        }
    }

}
