package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 报销单关联私户采购入库（预占、校验、核销回写、反冲与视图填充）服务。
 */
public interface ReimbursePurchaseAdvanceService {

    boolean hasLinks(Long reimburseId);

    void deleteLinksByReimburseId(Long reimburseId);

    void validateAvailabilityForApproval(Long reimburseId, BigDecimal approvedAmount);

    /**
     * 若报销单关联采购入库，按行锁升序回写已付金额与 advance_reimburse_id；未关联返回 false。
     */
    boolean settleLinksIfPresent(ErpFinReimburseDO reimburse);

    void revertLinks(ErpFinReimburseDO reimburse);

    /**
     * 计算所有已审批未结清报销（可排除指定单据）对各采购入库单的在途转移占用金额。
     */
    Map<Long, BigDecimal> resolvePendingTransfers(Long excludeReimburseId);

    List<ReimbursePurchaseInRespVO> getEligiblePurchaseInList(Long projectId, String keyword);

    Map<Long, List<ReimbursePurchaseInRespVO>> buildPurchaseInRespVOMap(List<ErpFinReimburseDO> reimburses);

    void validateNoActiveReimburseLink(Long purchaseInId);

}
