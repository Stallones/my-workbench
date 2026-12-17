package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.ProjectWeights;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineSettlementService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_MACHINE_PAYEE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.MULTI_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.SOURCE_GROUP_MACHINE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.distributeAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.proportionalShare;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveSingleProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.sumWeights;

/**
 * 机械月结应付源单生命周期实现
 */
@Component
@Order(50)
public class MachineSettlementPayableSource implements PayableSource {

    private final ErpMachineSettlementService machineSettlementService;
    private final ErpMachineSettlementMapper machineSettlementMapper;
    private final ErpMachineSettlementItemMapper machineSettlementItemMapper;
    private final PaymentAllocationWriter allocationWriter;

    public MachineSettlementPayableSource(
            ErpMachineSettlementService machineSettlementService,
            ErpMachineSettlementMapper machineSettlementMapper,
            ErpMachineSettlementItemMapper machineSettlementItemMapper,
            PaymentAllocationWriter allocationWriter) {
        this.machineSettlementService = machineSettlementService;
        this.machineSettlementMapper = machineSettlementMapper;
        this.machineSettlementItemMapper = machineSettlementItemMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.MACHINE_SETTLEMENT.getBizType();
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
        // 建单/改单即锁定月结行，避免并发付款把同一应付余额重复占用
        ErpMachineSettlementDO settlement = machineSettlementService.getSettlementForUpdate(bizId);
        if (!MachineSettlementStatusEnum.isPayable(settlement.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        BigDecimal payableAmount = scale(settlement.getPayableAmount());
        BigDecimal paidAmount = scale(settlement.getPaidAmount());
        if (payableAmount.subtract(paidAmount).signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                payableAmount,
                paidAmount,
                settlement.getProjectId(),
                settlement.getNo(),
                settlement.getSupplierId(),
                resolveSettlementProjectIds(settlement));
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
        // 先加行锁再复核可付状态；确认时已写成本，付款只回写已付金额
        ErpMachineSettlementDO settlement = machineSettlementService.getSettlementForUpdate(item.getBizId());
        if (!MachineSettlementStatusEnum.isPayable(settlement.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, item.getBizType(), item.getBizId());
        }
        if (!PayeeTypeEnum.SUPPLIER.getType().equals(payment.getPayeeType())
                || !Objects.equals(settlement.getSupplierId(), payment.getPayeeId())) {
            throw exception(PAYMENT_MACHINE_PAYEE_INVALID);
        }
        item.setPayableAmount(scale(settlement.getPayableAmount()));
        item.setPaidAmount(scale(settlement.getPaidAmount()));
        item.setProjectId(settlement.getProjectId());
        item.setBizNo(settlement.getNo());
        machineSettlementService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        writeMachineSettlementAllocation(payment, item, settlement);
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        machineSettlementService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        List<ErpMachineSettlementDO> settlements = machineSettlementMapper.selectListByStatuses(
                List.of(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        MachineSettlementStatusEnum.PAID.getStatus()));
        if (CollUtil.isEmpty(settlements)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpMachineSettlementItemDO>> settlementItemMap = loadMachineSettlementItems(settlements);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpMachineSettlementDO settlement : settlements) {
            BigDecimal totalAmount = scale(settlement.getPayableAmount());
            BigDecimal paidAmount = scale(settlement.getPaidAmount());
            ProjectWeights weights = buildPositiveWeights(
                    settlementItemMap.getOrDefault(settlement.getId(), Collections.emptyList()),
                    settlement.getProjectId());
            Long singleProjectId = resolveSingleProject(settlement.getProjectId(), weights);
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    rows.add(buildPayableRow(bizType(), "机械月结",
                            settlement.getId(), settlement.getNo(), settlement.getSettleDate(), projectId,
                            MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                            totalAmount, paidAmount, false));
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    rows.add(buildPayableRow(bizType(), "机械月结",
                            settlement.getId(), settlement.getNo(), settlement.getSettleDate(), projectId,
                            MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                            proportionalShare(totalAmount, weight, weights.totalWeight()),
                            proportionalShare(paidAmount, weight, weights.totalWeight()), true));
                }
                continue;
            }
            rows.add(buildPayableRow(bizType(), "机械月结",
                    settlement.getId(), settlement.getNo(), settlement.getSettleDate(), singleProjectId,
                    MULTI_PROJECT_NAME, PayeeTypeEnum.SUPPLIER.getType(), settlement.getSupplierId(),
                    totalAmount, paidAmount, singleProjectId == null));
        }
        return rows;
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpMachineSettlementDO> settlements = machineSettlementMapper.selectListByStatuses(
                List.of(MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        MachineSettlementStatusEnum.PAID.getStatus()));
        if (CollUtil.isEmpty(settlements)) {
            return;
        }
        Map<Long, List<ErpMachineSettlementItemDO>> settlementItemMap = loadMachineSettlementItems(settlements);
        for (ErpMachineSettlementDO settlement : settlements) {
            BigDecimal unpaidAmount = scale(settlement.getPayableAmount())
                    .subtract(scale(settlement.getPaidAmount()));
            if (unpaidAmount.signum() == 0) {
                continue;
            }
            ProjectWeights weights = buildPositiveWeights(
                    settlementItemMap.getOrDefault(settlement.getId(), Collections.emptyList()),
                    settlement.getProjectId());
            if (weights.totalWeight().signum() > 0) {
                distributeAmount(amountsByProject, unpaidAmount, weights, estimatedProjectIds);
            } else {
                addAmount(amountsByProject, settlement.getProjectId(), unpaidAmount);
            }
        }
    }

    private void writeMachineSettlementAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                                  ErpMachineSettlementDO settlement) {
        // 过账分摊允许负数调整扣减参与净额权重（weight.signum() != 0），无项目时强制报错
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        List<ErpMachineSettlementItemDO> sourceItems =
                machineSettlementService.getSettlementItemList(item.getBizId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpMachineSettlementItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : settlement.getProjectId();
                BigDecimal weight = scale(sourceItem.getAmount());
                if (projectId != null && weight.signum() != 0) {
                    weights.merge(projectId, weight, BigDecimal::add);
                }
            }
        }
        Long fallbackProjectId = settlement.getProjectId() != null
                ? settlement.getProjectId() : payment.getProjectId();
        allocationWriter.writeWeightedAllocation(payment, item, weights, fallbackProjectId, true);
    }

    private Set<Long> resolveSettlementProjectIds(ErpMachineSettlementDO settlement) {
        Set<Long> projectIds = new LinkedHashSet<>();
        if (settlement.getProjectId() != null) {
            projectIds.add(settlement.getProjectId());
            return projectIds;
        }
        List<ErpMachineSettlementItemDO> sourceItems =
                machineSettlementService.getSettlementItemList(settlement.getId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpMachineSettlementItemDO sourceItem : sourceItems) {
                if (sourceItem.getProjectId() != null) {
                    projectIds.add(sourceItem.getProjectId());
                }
            }
        }
        return projectIds;
    }

    private Map<Long, List<ErpMachineSettlementItemDO>> loadMachineSettlementItems(
            List<ErpMachineSettlementDO> settlements) {
        Set<Long> settlementIds = new LinkedHashSet<>();
        settlements.forEach(settlement -> settlementIds.add(settlement.getId()));
        List<ErpMachineSettlementItemDO> items = machineSettlementItemMapper.selectList(
                new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                        .in(ErpMachineSettlementItemDO::getSettlementId, settlementIds)
                        .eq(ErpMachineSettlementItemDO::getIsActive, 1));
        Map<Long, List<ErpMachineSettlementItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getSettlementId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private static ProjectWeights buildPositiveWeights(List<ErpMachineSettlementItemDO> items,
                                                       Long fallbackProjectId) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpMachineSettlementItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getAmount());
            // 应付池按正权重归集：负数调整不生成负应付行，其抵扣由正数项目共同吸收
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

}
