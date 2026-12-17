package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import java.util.Collection;
import java.util.Map;

/**
 * 统一来源单据号解析器：按来源业务类型与主键集合批量反查业务单号。
 */
public interface DocumentNoResolver {

    /**
     * 批量解析多个来源类型的单据号。
     *
     * @param idsBySourceType sourceType -> 来源主键集合
     * @return sourceType -> (sourceId -> sourceNo)
     */
    Map<String, Map<Long, String>> resolveDocumentNos(Map<String, ? extends Collection<Long>> idsBySourceType);

    /**
     * 解析单一来源类型的单据号映射。
     *
     * @param sourceType 来源业务类型（{@link cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants}）
     * @param ids        来源单据主键集合
     * @return sourceId -> sourceNo
     */
    Map<Long, String> resolveDocumentNos(String sourceType, Collection<Long> ids);

}
