package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.ProjectWeights;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.MULTI_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.distributeAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.proportionalShare;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveSingleProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.sumWeights;

/**
 * 工资单应付源单生命周期实现
 */
@Component
@Order(30)
public class PayrollPayableSource implements PayableSource {

    private final ErpPayrollService payrollService;
    private final ErpPayrollMapper payrollMapper;
    private final ErpPayrollItemMapper payrollItemMapper;
    private final PaymentAllocationWriter allocationWriter;

    public PayrollPayableSource(
            ErpPayrollService payrollService,
            ErpPayrollMapper payrollMapper,
            ErpPayrollItemMapper payrollItemMapper,
            PaymentAllocationWriter allocationWriter) {
        this.payrollService = payrollService;
        this.payrollMapper = payrollMapper;
        this.payrollItemMapper = payrollItemMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.PAYROLL.getBizType();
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
        ErpPayrollDO payroll = payrollService.validatePayrollExists(bizId);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        Long projectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        return new PayableSourceSnapshot(
                scale(payroll.getTotalNetAmount()),
                scale(payroll.getPaidAmount()),
                projectId,
                payroll.getNo(),
                null,
                resolvePayrollProjectIds(payroll, projectId));
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        // 重新读取可付金额，由工资 Service 行锁内再次校验并回写
        ErpPayrollDO payroll = payrollService.validatePayrollExists(item.getBizId());
        item.setPayableAmount(scale(payroll.getTotalNetAmount()));
        item.setPaidAmount(scale(payroll.getPaidAmount()));
        payrollService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        writePayrollAllocation(payment, item, payroll);
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        payrollService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus())
                        .orderByDesc(ErpPayrollDO::getId));
        if (CollUtil.isEmpty(payrolls)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpPayrollItemDO>> payrollItemMap = loadPayrollItems(payrolls);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpPayrollDO payroll : payrolls) {
            ProjectWeights weights = buildPayrollWeights(payroll,
                    payrollItemMap.getOrDefault(payroll.getId(), Collections.emptyList()));
            Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                    ? payroll.getScopeId() : null;
            BigDecimal totalAmount = scale(payroll.getTotalNetAmount());
            BigDecimal paidAmount = scale(payroll.getPaidAmount());
            String payeeType;
            Long payeeHeaderId;
            String payeeName;
            if (PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType())
                    && payroll.getScopeId() != null) {
                payeeType = PayeeTypeEnum.TEAM.getType();
                payeeHeaderId = payroll.getScopeId();
                payeeName = null;
            } else {
                payeeType = PayeeTypeEnum.OTHER.getType();
                payeeHeaderId = null;
                payeeName = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                        ? "项目工资单" : "全公司工资单";
            }
            Long singleProjectId = resolveSingleProject(fallbackProjectId, weights);
            LocalDate sourceDate = payrollPeriodEnd(payroll.getPeriodYm());
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, totalAmount, paidAmount, false);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    BigDecimal projectTotal = proportionalShare(totalAmount, weight, weights.totalWeight());
                    BigDecimal projectPaid = proportionalShare(paidAmount, weight, weights.totalWeight());
                    PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, projectTotal, projectPaid, true);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                }
                continue;
            }
            PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                    payroll.getNo(), sourceDate, singleProjectId, MULTI_PROJECT_NAME, payeeType,
                    payeeHeaderId, totalAmount, paidAmount, singleProjectId == null);
            row.setPayeeName(payeeName);
            rows.add(row);
        }
        return rows;
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus()));
        if (CollUtil.isEmpty(payrolls)) {
            return;
        }
        Map<Long, List<ErpPayrollItemDO>> payrollItemMap = loadPayrollItems(payrolls);
        for (ErpPayrollDO payroll : payrolls) {
            BigDecimal unpaidAmount = scale(payroll.getTotalNetAmount())
                    .subtract(scale(payroll.getPaidAmount()));
            if (unpaidAmount.signum() == 0) {
                continue;
            }
            ProjectWeights weights = buildPayrollWeights(payroll,
                    payrollItemMap.getOrDefault(payroll.getId(), Collections.emptyList()));
            if (weights.totalWeight().signum() > 0) {
                distributeAmount(amountsByProject, unpaidAmount, weights, estimatedProjectIds);
            } else if (PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())) {
                addAmount(amountsByProject, payroll.getScopeId(), unpaidAmount);
            }
        }
    }

    private void writePayrollAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item, ErpPayrollDO payroll) {
        Long scopeProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        List<ErpPayrollItemDO> sourceItems = payrollItemMapper.selectListByPayrollId(item.getBizId());
        ProjectWeights weights = buildPayrollWeights(payroll,
                sourceItems != null ? sourceItems : Collections.emptyList());
        Long fallbackProjectId = scopeProjectId != null ? scopeProjectId : payment.getProjectId();
        allocationWriter.writeWeightedAllocation(payment, item, weights.weights(), fallbackProjectId, false);
    }

    private Set<Long> resolvePayrollProjectIds(ErpPayrollDO payroll, Long scopeProjectId) {
        Set<Long> projectIds = new LinkedHashSet<>();
        List<ErpPayrollItemDO> sourceItems = payrollItemMapper.selectListByPayrollId(payroll.getId());
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpPayrollItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : scopeProjectId;
                if (projectId != null) {
                    projectIds.add(projectId);
                }
            }
        }
        if (projectIds.isEmpty() && scopeProjectId != null) {
            projectIds.add(scopeProjectId);
        }
        return projectIds;
    }

    private Map<Long, List<ErpPayrollItemDO>> loadPayrollItems(List<ErpPayrollDO> payrolls) {
        Set<Long> payrollIds = new LinkedHashSet<>();
        payrolls.forEach(payroll -> payrollIds.add(payroll.getId()));
        List<ErpPayrollItemDO> items = payrollItemMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollItemDO>().in(ErpPayrollItemDO::getPayrollId, payrollIds));
        Map<Long, List<ErpPayrollItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getPayrollId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private static ProjectWeights buildPayrollWeights(ErpPayrollDO payroll, List<ErpPayrollItemDO> items) {
        Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getNetAmount());
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

    private static LocalDate payrollPeriodEnd(String periodYm) {
        if (periodYm == null) {
            return null;
        }
        try {
            return YearMonth.parse(periodYm).atEndOfMonth();
        } catch (RuntimeException ex) {
            return null;
        }
    }

}
