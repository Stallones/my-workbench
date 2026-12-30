package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferSaveReqVO;
import jakarta.validation.Valid;

/**
 * erp 账户转账 Service 接口
 */
public interface ErpFundTransferService {

    /**
     * 获得账户转账详情（含双方银行快照与电子回单附件）
     *
     * @param id 转账编号
     * @return 账户转账详情
     */
    FundAccountTransferRespVO getAccountTransfer(Long id);

    /**
     * 获得账户转账分页
     *
     * @param pageReqVO 分页查询
     * @return 账户转账分页
     */
    PageResult<FundAccountTransferRespVO> getAccountTransferPage(@Valid FundAccountTransferPageReqVO pageReqVO);

    /**
     * 创建账户转账（保存即生效）
     *
     * @param createReqVO 创建信息
     * @return 转账编号
     */
    Long createAccountTransfer(@Valid FundAccountTransferSaveReqVO createReqVO);

    /**
     * 作废账户转账（仅已生效可作废）
     *
     * @param id 转账编号
     */
    void voidAccountTransfer(Long id);

}
