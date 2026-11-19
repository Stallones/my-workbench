package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingDetailRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.aging.AgingSummaryRespVO;

import java.util.List;

/**
 * erp 应收账龄 Service 接口（只读、无锁）
 *
 * 范围：status in (0,10) 且 unreceived_amount > 0 的应收；质保金台账余额单独汇总、不进桶。
 */
public interface ErpFinReceivableAgingService {

    /**
     * 账龄汇总：6 个固定桶 + 未收合计 + 质保金余额
     *
     * @param reqVO 查询条件，asOfDate 为空取当天
     * @return 账龄汇总
     */
    AgingSummaryRespVO getAgingSummary(AgingReqVO reqVO);

    /**
     * 账龄明细：客户/项目/合同/应收号/到期日/金额/已收/未收/逾期天数/桶
     *
     * @param reqVO 查询条件，asOfDate 为空取当天
     * @return 账龄明细
     */
    List<AgingDetailRespVO> getAgingDetail(AgingReqVO reqVO);

}
