package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import jakarta.validation.Valid;

/**
 * erp 项目成本 Service 接口
 */
public interface ErpProjectCostService {

    /**
     * 新增一条正向成本
     *
     * 幂等：sourceType + sourceId + sourceItemId + costCodeId 相同且 direction = 1 时，
     * 返回已存在的成本编号，不重复插入
     *
     * @param createReqVO 成本信息
     * @return 成本编号
     */
    Long addCost(@Valid ProjectCostSaveReqVO createReqVO);

    /**
     * 反冲指定来源的全部正向成本
     *
     * 逐条插入 direction = -1、amount = -原金额、reversalOf = 原成本编号 的反向分录；
     * 幂等：已被反冲过的正向成本不会重复反冲。
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     */
    void reverseCost(String sourceType, Long sourceId);

    /**
     * 反冲指定来源单据 + 明细的全部正向成本
     *
     * 仅处理 sourceId + sourceItemId 匹配的成本，用于付款单按明细回滚税金/其他成本。
     *
     * @param sourceType   来源类型
     * @param sourceId     来源单据编号
     * @param sourceItemId 来源明细编号
     */
    void reverseCostBySourceItem(String sourceType, Long sourceId, Long sourceItemId);

    /**
     * 重新激活指定来源单据 + 明细的成本
     *
     * 逻辑删除该来源明细的反向分录，使原正向成本重新成为未反冲；付款失败重发前调用。
     *
     * @param sourceType   来源类型
     * @param sourceId     来源单据编号
     * @param sourceItemId 来源明细编号
     */
    void reactivateCost(String sourceType, Long sourceId, Long sourceItemId);

    /**
     * 获得项目成本分页
     *
     * @param pageReqVO 分页查询
     * @return 项目成本分页
     */
    PageResult<ProjectCostRespVO> getProjectCostPage(ProjectCostPageReqVO pageReqVO);

}
