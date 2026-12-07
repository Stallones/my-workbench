package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import jakarta.validation.Valid;

/**
 * erp 项目成本 Service 接口
 *
 * 版本化双路径：
 * - 路径 A（付款失败重试）：postingVersion 恒为 0，reverseCostBySourceItem → reactivateCost → addCost 幂等复用原分录；
 * - 路径 B（单据反审核重审）：每次审核使用新 postingVersion 写入全新原分录，反审核只反冲对应版本并永久保留审计链。
 */
public interface ErpProjectCostService {

    /**
     * 新增一条正向原业务成本
     *
     * 幂等：sourceType + sourceId + sourceItemId + costCodeId + projectId + postingVersion 相同且
     * reversalOf 为空时，返回已存在的成本编号，不重复插入。
     *
     * @param createReqVO 成本信息
     * @return 成本编号
     */
    Long addCost(@Valid ProjectCostSaveReqVO createReqVO);

    /**
     * 重新过账一条正向原业务成本
     *
     * 用于“反冲后再次确认/核销”的场景：先重新激活该来源明细已反冲的原分录，
     * 若原分录存在则更新金额、日期、成本类型与备注，否则按 {@link #addCost(ProjectCostSaveReqVO)} 新建。
     *
     * @param reqVO 成本信息
     * @return 成本编号
     */
    Long repostCost(@Valid ProjectCostSaveReqVO reqVO);

    /**
     * 新增一条负向原业务成本（原业务本身就是减少成本，如采购退货、负调整）
     *
     * amount 以正数传入（> 0），落库为 amount = -abs(amount)、direction = -1、reversalOf = null；
     * 幂等口径同 {@link #addCost(ProjectCostSaveReqVO)}（6 键 + reversalOf 为空）。
     *
     * @param reqVO 成本信息，amount 必须大于 0
     * @return 成本编号
     */
    Long addOffsetCost(@Valid ProjectCostOffsetSaveReqVO reqVO);

    /**
     * 反冲指定来源的全部未反冲原业务成本（含正向与负向原分录）
     *
     * 逐条插入 amount = -原金额、direction = -原方向、reversalOf = 原成本编号、postingVersion = 原版本 的对称分录；
     * 幂等：已被反冲过的原分录不会重复反冲。
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     */
    void reverseCost(String sourceType, Long sourceId);

    /**
     * 反冲指定来源 + 过账版本的未反冲原业务成本
     *
     * 单据反审核专用：只反冲该版本审核时写入的原分录，不能误冲其他版本。
     * 负向原分录（direction = -1）同样会被反冲为 direction = +1 的对称分录。
     *
     * @param sourceType     来源类型
     * @param sourceId       来源单据编号
     * @param postingVersion 审核时写入的过账版本
     */
    void reverseCost(String sourceType, Long sourceId, Integer postingVersion);

    /**
     * 反冲指定来源单据 + 明细的全部未反冲原业务成本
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
     * 判断指定来源是否已存在未反冲的原业务成本
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     * @return 是否存在
     */
    boolean hasUnreversedCost(String sourceType, Long sourceId);

    /**
     * 获得项目成本分页
     *
     * @param pageReqVO 分页查询
     * @return 项目成本分页
     */
    PageResult<ProjectCostRespVO> getProjectCostPage(ProjectCostPageReqVO pageReqVO);

}
