package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * {@link CounterpartyResolver} 默认实现
 */
@Component
public class DefaultCounterpartyResolver implements CounterpartyResolver {

    public static final String TYPE_CUSTOMER = "CUSTOMER";
    public static final String TYPE_ACCOUNT = "ACCOUNT";

    private final ErpArchiveLookupMapper archiveLookupMapper;
    private final ErpMasterDataAdapter erpAdapter;
    private final ErpFinPaymentItemMapper paymentItemMapper;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpMealRecordMapper mealRecordMapper;
    private final ErpMealSettlementMapper mealSettlementMapper;

    @Autowired
    public DefaultCounterpartyResolver(
            ErpArchiveLookupMapper archiveLookupMapper,
            ErpMasterDataAdapter erpAdapter,
            ErpFinPaymentItemMapper paymentItemMapper,
            @Autowired(required = false) ErpFinReimburseMapper reimburseMapper,
            @Autowired(required = false) ErpMealRecordMapper mealRecordMapper,
            @Autowired(required = false) ErpMealSettlementMapper mealSettlementMapper) {
        this.archiveLookupMapper = archiveLookupMapper;
        this.erpAdapter = erpAdapter;
        this.paymentItemMapper = paymentItemMapper;
        this.reimburseMapper = reimburseMapper;
        this.mealRecordMapper = mealRecordMapper;
        this.mealSettlementMapper = mealSettlementMapper;
    }

    public DefaultCounterpartyResolver(
            ErpArchiveLookupMapper archiveLookupMapper,
            ErpMasterDataAdapter erpAdapter,
            ErpFinPaymentItemMapper paymentItemMapper,
            ErpFinReimburseMapper reimburseMapper,
            ErpMealRecordMapper mealRecordMapper) {
        this(archiveLookupMapper, erpAdapter, paymentItemMapper, reimburseMapper, mealRecordMapper, null);
    }

    @Override
    public Map<CounterpartyKey, String> resolveNames(Collection<CounterpartyKey> keys) {
        if (CollUtil.isEmpty(keys)) {
            return Collections.emptyMap();
        }
        Set<Long> workerIds = new LinkedHashSet<>();
        Set<Long> teamIds = new LinkedHashSet<>();
        Set<Long> employeeIds = new LinkedHashSet<>();
        Set<Long> supplierIds = new LinkedHashSet<>();
        Set<Long> customerIds = new LinkedHashSet<>();
        Set<Long> accountIds = new LinkedHashSet<>();
        for (CounterpartyKey key : keys) {
            if (key == null || StrUtil.isBlank(key.counterpartyType()) || key.counterpartyId() == null) {
                continue;
            }
            String normalizedType = normalizeType(key.counterpartyType());
            if (PayeeTypeEnum.WORKER.getType().equals(normalizedType)) {
                workerIds.add(key.counterpartyId());
            } else if (PayeeTypeEnum.TEAM.getType().equals(normalizedType)) {
                teamIds.add(key.counterpartyId());
            } else if (PayeeTypeEnum.EMPLOYEE.getType().equals(normalizedType)) {
                employeeIds.add(key.counterpartyId());
            } else if (PayeeTypeEnum.SUPPLIER.getType().equals(normalizedType)) {
                supplierIds.add(key.counterpartyId());
            } else if (TYPE_CUSTOMER.equals(normalizedType)) {
                customerIds.add(key.counterpartyId());
            } else if (TYPE_ACCOUNT.equals(normalizedType)) {
                accountIds.add(key.counterpartyId());
            }
        }
        Map<Long, String> workerMap = workerIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectWorkersIncludingDeleted(workerIds));
        Map<Long, String> teamMap = teamIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectTeamsIncludingDeleted(teamIds));
        Map<Long, String> employeeMap = employeeIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectSystemUsersIncludingDeleted(employeeIds));
        Map<Long, ErpSupplierDO> supplierMap = supplierIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getSupplierMap(supplierIds);
        Map<Long, ErpCustomerDO> customerMap = customerIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getCustomerMap(customerIds);
        Map<Long, ErpAccountDO> accountMap = accountIds.isEmpty() ? Collections.emptyMap()
                : erpAdapter.getAccountMap(accountIds);

        Map<CounterpartyKey, String> result = new LinkedHashMap<>();
        for (CounterpartyKey key : keys) {
            if (key == null || StrUtil.isBlank(key.counterpartyType()) || key.counterpartyId() == null) {
                continue;
            }
            String normalizedType = normalizeType(key.counterpartyType());
            String name = lookupName(normalizedType, key.counterpartyId(),
                    workerMap, teamMap, employeeMap, supplierMap, customerMap, accountMap);
            if (StrUtil.isNotBlank(name)) {
                result.put(key, name);
            }
        }
        return result;
    }

    @Override
    public Map<Long, String> resolveFallbackPaymentPayeeNames(Map<Long, String> missingPaymentTypesById) {
        if (CollUtil.isEmpty(missingPaymentTypesById)) {
            return Collections.emptyMap();
        }
        Set<Long> reimbursePaymentIds = new LinkedHashSet<>();
        Set<Long> mealPaymentIds = new LinkedHashSet<>();
        missingPaymentTypesById.forEach((paymentId, paymentType) -> {
            if (paymentId == null) {
                return;
            }
            if (PaymentTypeEnum.REIMBURSE.getType().equals(paymentType)) {
                reimbursePaymentIds.add(paymentId);
            } else if (PaymentTypeEnum.MEAL.getType().equals(paymentType)) {
                mealPaymentIds.add(paymentId);
            }
        });
        Map<Long, String> result = new LinkedHashMap<>();
        resolveReimburseFallbackNames(reimbursePaymentIds, result);
        resolveMealFallbackNames(mealPaymentIds, result);
        return result;
    }

    private void resolveReimburseFallbackNames(Set<Long> paymentIds, Map<Long, String> result) {
        if (paymentIds.isEmpty() || reimburseMapper == null) {
            return;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                        .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                        .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.REIMBURSE.getBizType())
                        .orderByAsc(ErpFinPaymentItemDO::getId));
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Set<Long> reimburseIds = convertSet(items, ErpFinPaymentItemDO::getBizId);
        reimburseIds.removeIf(Objects::isNull);
        if (reimburseIds.isEmpty()) {
            return;
        }
        Map<Long, ErpFinReimburseDO> reimburseMap = convertMap(
                reimburseMapper.selectBatchIds(reimburseIds), ErpFinReimburseDO::getId);
        Set<CounterpartyKey> claimantKeys = new LinkedHashSet<>();
        for (ErpFinReimburseDO reimburse : reimburseMap.values()) {
            CounterpartyKey claimantKey = toReimburseClaimantKey(reimburse);
            if (claimantKey != null) {
                claimantKeys.add(claimantKey);
            }
        }
        Map<CounterpartyKey, String> resolvedClaimantNames = resolveNames(claimantKeys);
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            ErpFinReimburseDO reimburse = reimburseMap.get(item.getBizId());
            if (reimburse == null) {
                continue;
            }
            CounterpartyKey claimantKey = toReimburseClaimantKey(reimburse);
            String name = claimantKey != null ? resolvedClaimantNames.get(claimantKey) : null;
            if (StrUtil.isBlank(name)) {
                name = StrUtil.trimToNull(reimburse.getClaimantName());
            }
            if (StrUtil.isNotBlank(name)) {
                namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(name);
            }
        }
        namesByPayment.forEach((paymentId, names) -> {
            if (CollUtil.isNotEmpty(names)) {
                result.put(paymentId, String.join("、", names));
            }
        });
    }

    private static CounterpartyKey toReimburseClaimantKey(ErpFinReimburseDO reimburse) {
        if (reimburse == null || reimburse.getClaimantId() == null
                || reimburse.getClaimantId() <= 0 || StrUtil.isBlank(reimburse.getClaimantType())) {
            return null;
        }
        String type = reimburse.getClaimantType().trim().toUpperCase();
        if (PayeeTypeEnum.OTHER.getType().equals(type)) {
            return null;
        }
        return new CounterpartyKey(type, reimburse.getClaimantId());
    }

    private void resolveMealFallbackNames(Set<Long> paymentIds, Map<Long, String> result) {
        if (paymentIds.isEmpty()) {
            return;
        }
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        if (mealSettlementMapper != null) {
            List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                    new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                            .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                            .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.MEAL_SETTLEMENT.getBizType())
                            .orderByAsc(ErpFinPaymentItemDO::getId));
            Set<Long> settlementIds = convertSet(items, ErpFinPaymentItemDO::getBizId);
            settlementIds.removeIf(Objects::isNull);
            if (!settlementIds.isEmpty()) {
                Map<Long, ErpMealSettlementDO> settlementMap = convertMap(
                        mealSettlementMapper.selectBatchIds(settlementIds), ErpMealSettlementDO::getId);
                for (ErpFinPaymentItemDO item : items) {
                    ErpMealSettlementDO settlement = settlementMap.get(item.getBizId());
                    if (settlement != null && StrUtil.isNotBlank(settlement.getPayeeName())) {
                        namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                                .add(settlement.getPayeeName().trim());
                    }
                }
            }
        }
        if (mealRecordMapper != null) {
            List<ErpFinPaymentItemDO> items = paymentItemMapper.selectList(
                    new LambdaQueryWrapper<ErpFinPaymentItemDO>()
                            .in(ErpFinPaymentItemDO::getPaymentId, paymentIds)
                            .eq(ErpFinPaymentItemDO::getBizType, PaymentItemBizTypeEnum.MEAL_RECORD.getBizType())
                            .orderByAsc(ErpFinPaymentItemDO::getId));
            Set<Long> mealRecordIds = convertSet(items, ErpFinPaymentItemDO::getBizId);
            mealRecordIds.removeIf(Objects::isNull);
            if (!mealRecordIds.isEmpty()) {
                Map<Long, ErpMealRecordDO> recordMap = convertMap(
                        mealRecordMapper.selectBatchIds(mealRecordIds), ErpMealRecordDO::getId);
                for (ErpFinPaymentItemDO item : items) {
                    ErpMealRecordDO record = recordMap.get(item.getBizId());
                    if (record != null && StrUtil.isNotBlank(record.getPayeeName())) {
                        namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                                .add(record.getPayeeName().trim());
                    }
                }
            }
        }
        for (Long paymentId : paymentIds) {
            LinkedHashSet<String> names = namesByPayment.get(paymentId);
            result.put(paymentId, CollUtil.isNotEmpty(names) ? String.join("、", names) : "餐费");
        }
    }

    private static String normalizeType(String type) {
        // D-027：分包商在付款/总账中存供应商编号，统一按 SUPPLIER 解析名称
        if (PayeeTypeEnum.SUBCONTRACTOR.getType().equals(type)) {
            return PayeeTypeEnum.SUPPLIER.getType();
        }
        return type;
    }

    private static String lookupName(
            String type, Long id,
            Map<Long, String> workerMap,
            Map<Long, String> teamMap,
            Map<Long, String> employeeMap,
            Map<Long, ErpSupplierDO> supplierMap,
            Map<Long, ErpCustomerDO> customerMap,
            Map<Long, ErpAccountDO> accountMap) {
        if (PayeeTypeEnum.WORKER.getType().equals(type)) {
            return workerMap.get(id);
        }
        if (PayeeTypeEnum.TEAM.getType().equals(type)) {
            return teamMap.get(id);
        }
        if (PayeeTypeEnum.EMPLOYEE.getType().equals(type)) {
            return employeeMap.get(id);
        }
        if (PayeeTypeEnum.SUPPLIER.getType().equals(type)) {
            ErpSupplierDO supplier = supplierMap.get(id);
            return supplier != null ? supplier.getName() : null;
        }
        if (TYPE_CUSTOMER.equals(type)) {
            ErpCustomerDO customer = customerMap.get(id);
            return customer != null ? customer.getName() : null;
        }
        if (TYPE_ACCOUNT.equals(type)) {
            ErpAccountDO account = accountMap.get(id);
            return account != null ? account.getName() : null;
        }
        return null;
    }

    private static Map<Long, String> toArchiveNameMap(
            List<ErpArchiveLookupMapper.ArchiveNameRow> rows) {
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new LinkedHashMap<>(rows.size());
        for (ErpArchiveLookupMapper.ArchiveNameRow row : rows) {
            if (row != null && row.getId() != null && StrUtil.isNotBlank(row.getName())) {
                result.put(row.getId(), row.getName().trim());
            }
        }
        return result;
    }

}
