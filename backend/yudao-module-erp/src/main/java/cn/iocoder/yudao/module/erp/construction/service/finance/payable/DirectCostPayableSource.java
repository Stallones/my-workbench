package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PROJECT_REQUIRED_FOR_COST;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 直接成本类手工付款明细实现（如 TAX 税金 / OTHER 其他支出）：
 * 过账时通过 {@link ErpProjectCostService}（满足 FIN-1）写成本台账并落单项目精确分摊。
 */
public class DirectCostPayableSource implements PayableSource {

    private final String bizType;
    private final String costType;
    private final ErpProjectCostService projectCostService;
    private final PaymentAllocationWriter allocationWriter;

    public DirectCostPayableSource(
            String bizType,
            String costType,
            ErpProjectCostService projectCostService,
            PaymentAllocationWriter allocationWriter) {
        this.bizType = bizType;
        this.costType = costType;
        this.projectCostService = projectCostService;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return bizType;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        return new PayableSourceSnapshot(scale(amount), zero(), null, null, null, Collections.emptySet());
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        if (payment.getProjectId() == null) {
            throw exception(PAYMENT_PROJECT_REQUIRED_FOR_COST, payment.getId());
        }
        item.setPayableAmount(scale(item.getAmount()));
        item.setPaidAmount(zero());
        ProjectCostSaveReqVO costReqVO = new ProjectCostSaveReqVO();
        costReqVO.setProjectId(payment.getProjectId());
        costReqVO.setCostType(costType);
        costReqVO.setCostCodeId(0L);
        costReqVO.setSourceType(DocumentBizTypeConstants.PAYMENT);
        costReqVO.setSourceId(payment.getId());
        costReqVO.setSourceItemId(item.getId());
        costReqVO.setAmount(scale(item.getAmount()));
        costReqVO.setBusinessDate(payment.getPaymentDate());
        costReqVO.setRemark("付款单 " + payment.getNo());
        // 重发前重新激活该明细已被反冲的正向成本，避免唯一索引 (source_type,source_id,source_item_id,cost_code_id) 冲突
        projectCostService.reactivateCost(DocumentBizTypeConstants.PAYMENT, payment.getId(), item.getId());
        projectCostService.addCost(costReqVO);
        allocationWriter.writeExactAllocation(payment, item, payment.getProjectId());
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        projectCostService.reverseCostBySourceItem(DocumentBizTypeConstants.PAYMENT, payment.getId(), item.getId());
    }

}
