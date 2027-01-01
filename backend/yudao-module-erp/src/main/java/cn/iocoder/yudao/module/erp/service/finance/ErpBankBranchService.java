package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankBranchRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.bankbranch.ErpBankRegionRespVO;

import java.util.List;

/**
 * 银行支行/CNAPS 联行号查询 Service
 */
public interface ErpBankBranchService {

    /**
     * 获取总行列表（常用大行置顶）
     */
    List<String> getBankNameList();

    /**
     * 获取有有效支行的省市级联列表
     *
     * @param bankName 总行名称（可选）
     */
    List<ErpBankRegionRespVO> getRegionList(String bankName);

    /**
     * 按总行、省市、支行关键词/联行号查询支行列表
     *
     * @param bankName 总行名称（可选）
     * @param province 省份（可选）
     * @param city     城市（可选）
     * @param keyword  支行关键词或联行号前缀（可选）
     * @param limit    返回条数上限（默认 20，最大 50）
     */
    List<ErpBankBranchRespVO> getBranchList(String bankName, String province, String city,
                                              String keyword, Integer limit);

}
