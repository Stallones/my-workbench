package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountBalanceRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountOpeningSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerLinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerPageRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 资金台账 Service 接口
 *
 * 只读汇总：账户期初 + ERP 已审核收款 - ERP 已审核付款 - erp 已过账付款。
 */
public interface ErpFundLedgerService {

    /**
     * 获得资金台账汇总
     *
     * @param reqVO 查询条件（账户/项目/日期）
     * @return 汇总
     */
    FundLedgerSummaryRespVO getFundLedgerSummary(@Valid FundLedgerSummaryReqVO reqVO);

    /**
     * 获得收支明细总账分页（按来源逐笔展示，带账户 Running Balance）
     *
     * @param pageReqVO 查询条件（账户/项目/日期/方向/来源/关键字）
     * @return 总账分页与汇总
     */
    FundLedgerPageRespVO getFundLedgerPage(@Valid FundLedgerLinePageReqVO pageReqVO);

    /**
     * 获得账户余额列表
     *
     * @param accountId 账户编号，为空时返回有期初或流水的全部账户
     * @return 账户余额列表
     */
    List<FundAccountBalanceRespVO> getAccountBalanceList(Long accountId);

    /**
     * 获得账户期初
     *
     * @param id 期初编号
     * @return 账户期初
     */
    FundAccountOpeningRespVO getAccountOpening(Long id);

    /**
     * 获得账户期初列表
     *
     * @param accountId 账户编号，为空时返回全部
     * @return 账户期初列表
     */
    List<FundAccountOpeningRespVO> getAccountOpeningList(Long accountId);

    /**
     * 保存账户期初（按 accountId upsert）
     *
     * @param saveReqVO 期初信息
     * @return 期初编号
     */
    Long saveAccountOpening(@Valid FundAccountOpeningSaveReqVO saveReqVO);

    /**
     * 删除账户期初
     *
     * @param id 期初编号
     */
    void deleteAccountOpening(Long id);

}
