package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import jakarta.validation.Valid;

/**
 * erp 其他收入/支出 Service 接口
 */
public interface ErpFundOtherEntryService {

    /**
     * 获得其他收入/支出分页
     *
     * @param pageReqVO 分页查询
     * @return 其他收支分页
     */
    PageResult<FundOtherEntryRespVO> getFundOtherEntryPage(@Valid FundOtherEntryPageReqVO pageReqVO);

    /**
     * 创建其他收入/支出（保存即生效）
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createFundOtherEntry(@Valid FundOtherEntrySaveReqVO createReqVO);

    /**
     * 作废其他收入/支出（仅已生效可作废）
     *
     * @param id 编号
     */
    void voidFundOtherEntry(Long id);

}
