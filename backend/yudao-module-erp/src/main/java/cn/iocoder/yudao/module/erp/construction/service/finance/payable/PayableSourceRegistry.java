package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_SOURCE_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ITEM_BIZ_TYPE_INVALID;

/**
 * {@link PayableSource} 注册表：按 {@code bizType} 唯一索引所有源单生命周期实现，
 * 并向应付台账提供分组筛选能力。
 */
@Component
public class PayableSourceRegistry {

    private final Map<String, PayableSource> sourcesByType;
    private final List<PayableSource> ledgerSources;

    public PayableSourceRegistry(List<PayableSource> sources) {
        Map<String, PayableSource> map = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(sources)) {
            for (PayableSource source : sources) {
                if (source == null || source.bizType() == null) {
                    continue;
                }
                PayableSource existing = map.putIfAbsent(source.bizType(), source);
                if (existing != null) {
                    throw new IllegalStateException("Duplicate PayableSource for bizType: " + source.bizType());
                }
            }
        }
        this.sourcesByType = Collections.unmodifiableMap(map);
        this.ledgerSources = map.values().stream()
                .filter(PayableSource::isPayableLedgerSource)
                .toList();
    }

    public PayableSource require(String bizType) {
        PayableSource source = bizType != null ? sourcesByType.get(bizType) : null;
        if (source == null) {
            throw exception(PAYMENT_ITEM_BIZ_TYPE_INVALID, bizType);
        }
        return source;
    }

    public List<PayableSource> allLedgerSources() {
        return ledgerSources;
    }

    public List<PayableSource> resolveLedgerSources(String sourceTypeOrGroup) {
        if (sourceTypeOrGroup == null) {
            return ledgerSources;
        }
        List<PayableSource> matched = ledgerSources.stream()
                .filter(source -> sourceTypeOrGroup.equals(source.bizType())
                        || Objects.equals(sourceTypeOrGroup, source.sourceGroup()))
                .toList();
        if (matched.isEmpty()) {
            throw exception(PAYABLE_SOURCE_TYPE_INVALID, sourceTypeOrGroup);
        }
        return matched;
    }

}
