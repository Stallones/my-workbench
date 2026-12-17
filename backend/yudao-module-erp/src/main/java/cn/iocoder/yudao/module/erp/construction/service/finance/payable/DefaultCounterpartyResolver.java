package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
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

    private final ErpWorkerService workerService;
    private final ErpTeamService teamService;
    private final AdminUserService adminUserService;
    private final ErpMasterDataAdapter erpAdapter;
    private final ErpFinPaymentItemMapper paymentItemMapper;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpMealRecordMapper mealRecordMapper;

    public DefaultCounterpartyResolver(
            ErpWorkerService workerService,
            ErpTeamService teamService,
            AdminUserService adminUserService,
            ErpMasterDataAdapter erpAdapter,
            ErpFinPaymentItemMapper paymentItemMapper,
            @Autowired(required = false) ErpFinReimburseMapper reimburseMapper,
            @Autowired(required = false) ErpMealRecordMapper mealRecordMapper) {
        this.workerService = workerService;
        this.teamService = teamService;
        this.adminUserService = adminUserService;
        this.erpAdapter = erpAdapter;
        this.paymentItemMapper = paymentItemMapper;
        this.reimburseMapper = reimburseMapper;
        this.mealRecordMapper = mealRecordMapper;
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
        Map<Long, ErpWorkerDO> workerMap = workerIds.isEmpty() ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Map<Long, ErpTeamDO> teamMap = teamIds.isEmpty() ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Map<Long, AdminUserDO> employeeMap = employeeIds.isEmpty() ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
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
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            ErpFinReimburseDO reimburse = reimburseMap.get(item.getBizId());
            if (reimburse != null && StrUtil.isNotBlank(reimburse.getClaimantName())) {
                namesByPayment.computeIfAbsent(item.getPaymentId(), key -> new LinkedHashSet<>())
                        .add(reimburse.getClaimantName().trim());
            }
        }
        namesByPayment.forEach((paymentId, names) -> {
            if (CollUtil.isNotEmpty(names)) {
                result.put(paymentId, String.join("、", names));
            }
        });
    }

    private void resolveMealFallbackNames(Set<Long> paymentIds, Map<Long, String> result) {
        if (paymentIds.isEmpty()) {
            return;
        }
        Map<Long, LinkedHashSet<String>> namesByPayment = new LinkedHashMap<>();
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
            Map<Long, ErpWorkerDO> workerMap,
            Map<Long, ErpTeamDO> teamMap,
            Map<Long, AdminUserDO> employeeMap,
            Map<Long, ErpSupplierDO> supplierMap,
            Map<Long, ErpCustomerDO> customerMap,
            Map<Long, ErpAccountDO> accountMap) {
        if (PayeeTypeEnum.WORKER.getType().equals(type)) {
            ErpWorkerDO worker = workerMap.get(id);
            return worker != null ? worker.getName() : null;
        }
        if (PayeeTypeEnum.TEAM.getType().equals(type)) {
            ErpTeamDO team = teamMap.get(id);
            return team != null ? team.getName() : null;
        }
        if (PayeeTypeEnum.EMPLOYEE.getType().equals(type)) {
            AdminUserDO employee = employeeMap.get(id);
            return employee != null ? employee.getNickname() : null;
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

}
