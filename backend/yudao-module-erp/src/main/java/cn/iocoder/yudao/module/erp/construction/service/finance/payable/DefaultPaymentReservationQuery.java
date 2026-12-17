package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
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
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * {@link PaymentReservationQuery} 默认实现：以 DRAFT / APPROVED 作为唯一待确认占用口径，
 * 并以批量主键查询消除循环 N+1。
 */
@Component
public class DefaultPaymentReservationQuery implements PaymentReservationQuery {

    private final ErpFinPaymentMapper paymentMapper;
    private final ErpFinPaymentItemMapper paymentItemMapper;

    public DefaultPaymentReservationQuery(
            ErpFinPaymentMapper paymentMapper,
            ErpFinPaymentItemMapper paymentItemMapper) {
        this.paymentMapper = paymentMapper;
        this.paymentItemMapper = paymentItemMapper;
    }

    @Override
    public boolean hasPendingPayment(String bizType, Long bizId) {
        if (StrUtil.isBlank(bizType) || bizId == null) {
            return false;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(items)) {
            return false;
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        if (CollUtil.isEmpty(paymentIds)) {
            return false;
        }
        return paymentMapper.selectBatchIds(paymentIds).stream()
                .anyMatch(DefaultPaymentReservationQuery::isPendingConfirm);
    }

    @Override
    public boolean hasActivePayment(String bizType, Long bizId) {
        if (StrUtil.isBlank(bizType) || bizId == null) {
            return false;
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(items)) {
            return false;
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        if (CollUtil.isEmpty(paymentIds)) {
            return false;
        }
        return paymentMapper.selectBatchIds(paymentIds).stream()
                .anyMatch(DefaultPaymentReservationQuery::isActivePayment);
    }

    @Override
    public Map<Long, PendingPaymentReservation> getPendingReservations(String bizType, Collection<Long> bizIds) {
        if (StrUtil.isBlank(bizType) || CollUtil.isEmpty(bizIds)) {
            return Collections.emptyMap();
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBizIds(bizType, bizIds);
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyMap();
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        if (CollUtil.isEmpty(paymentIds)) {
            return Collections.emptyMap();
        }
        Map<Long, ErpFinPaymentDO> paymentMap = convertMap(
                paymentMapper.selectBatchIds(paymentIds), ErpFinPaymentDO::getId);
        return aggregatePending(items, paymentMap, ErpFinPaymentItemDO::getBizId);
    }

    @Override
    public Map<String, PendingPaymentReservation> getAllPendingReservations() {
        List<ErpFinPaymentDO> pendingPayments = paymentMapper.selectListPendingConfirm();
        if (CollUtil.isEmpty(pendingPayments)) {
            return Collections.emptyMap();
        }
        Map<Long, ErpFinPaymentDO> paymentMap = convertMap(pendingPayments, ErpFinPaymentDO::getId);
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByPaymentIds(paymentMap.keySet());
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyMap();
        }
        return aggregatePending(items, paymentMap, item ->
                StrUtil.isBlank(item.getBizType()) || item.getBizId() == null
                        ? null : item.getBizType() + ":" + item.getBizId());
    }

    @Override
    public List<SourcePaymentRecord> getPaymentRecords(String bizType, Long bizId) {
        if (StrUtil.isBlank(bizType) || bizId == null) {
            return Collections.emptyList();
        }
        List<ErpFinPaymentItemDO> items = paymentItemMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        Set<Long> paymentIds = convertSet(items, ErpFinPaymentItemDO::getPaymentId);
        Map<Long, ErpFinPaymentDO> paymentMap = CollUtil.isEmpty(paymentIds) ? Collections.emptyMap()
                : convertMap(paymentMapper.selectBatchIds(paymentIds), ErpFinPaymentDO::getId);
        List<SourcePaymentRecord> records = new ArrayList<>(items.size());
        for (ErpFinPaymentItemDO item : items) {
            ErpFinPaymentDO payment = paymentMap.get(item.getPaymentId());
            if (payment == null) {
                continue;
            }
            records.add(new SourcePaymentRecord(
                    payment.getId(),
                    payment.getNo(),
                    payment.getPaymentDate(),
                    payment.getStatus(),
                    item.getStatus(),
                    scale(item.getAmount()),
                    item.getFailReason()));
        }
        return records;
    }

    private static <K> Map<K, PendingPaymentReservation> aggregatePending(
            List<ErpFinPaymentItemDO> items,
            Map<Long, ErpFinPaymentDO> paymentMap,
            Function<ErpFinPaymentItemDO, K> keyExtractor) {
        Map<K, BigDecimal> signedMap = new LinkedHashMap<>();
        Map<K, BigDecimal> absMap = new LinkedHashMap<>();
        Map<K, Set<String>> nosMap = new LinkedHashMap<>();
        for (ErpFinPaymentItemDO item : items) {
            K key = keyExtractor.apply(item);
            if (key == null) {
                continue;
            }
            ErpFinPaymentDO payment = paymentMap.get(item.getPaymentId());
            if (!isPendingConfirm(payment)) {
                continue;
            }
            BigDecimal signed = scale(item.getAmount());
            signedMap.merge(key, signed, BigDecimal::add);
            absMap.merge(key, signed.abs(), BigDecimal::add);
            String docNo = StrUtil.isNotBlank(payment.getNo()) ? payment.getNo() : "#" + payment.getId();
            nosMap.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(docNo);
        }
        if (signedMap.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<K, PendingPaymentReservation> result = new LinkedHashMap<>(signedMap.size());
        signedMap.forEach((key, signed) -> result.put(key, new PendingPaymentReservation(
                signed,
                absMap.getOrDefault(key, zero()),
                new ArrayList<>(nosMap.getOrDefault(key, Collections.emptySet())))));
        return result;
    }

    private static boolean isPendingConfirm(ErpFinPaymentDO payment) {
        if (payment == null) {
            return false;
        }
        return Objects.equals(payment.getStatus(), PaymentStatusEnum.DRAFT.getStatus())
                || Objects.equals(payment.getStatus(), PaymentStatusEnum.APPROVED.getStatus());
    }

    private static boolean isActivePayment(ErpFinPaymentDO payment) {
        if (payment == null) {
            return false;
        }
        return isPendingConfirm(payment)
                || Objects.equals(payment.getStatus(), PaymentStatusEnum.POSTED.getStatus());
    }

}
