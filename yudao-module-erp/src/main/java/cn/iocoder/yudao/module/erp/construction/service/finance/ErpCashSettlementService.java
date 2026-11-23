package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementSummaryRespVO;

/**
 * erp 收付款出纳池 Service 接口
 */
public interface ErpCashSettlementService {

    /**
     * 获得收款/付款聚合分页
     *
     * @param pageReqVO 分页查询
     * @return 聚合分页
     */
    PageResult<CashSettlementRespVO> getCashSettlementPage(CashSettlementPageReqVO pageReqVO);

    /**
     * 获得出纳池汇总
     *
     * @param projectId 项目编号，可为空
     * @return 汇总
     */
    CashSettlementSummaryRespVO getCashSettlementSummary(Long projectId);

}
