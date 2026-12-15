package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 项目成本台账 Mapper
 *
 * 版本化口径（V33）：
 * 1. 原业务分录：reversal_of IS NULL，包含 direction = 1（正常成本）与 direction = -1（退货/冲减）；
 *    唯一性由 (source_type, source_id, source_item_id, cost_code_id, project_id, posting_version) 保证；
 * 2. 反向分录：reversal_of IS NOT NULL，每条原分录最多一条有效反向分录；
 * 3. 查询一律不再硬编码 direction = 1，避免漏查负向原分录。
 */
@Mapper
public interface ErpProjectCostMapper extends BaseMapperX<ErpProjectCostDO> {

    /**
     * 已被有效反向分录指向的原分录编号子查询
     *
     * 子查询必须显式排除逻辑删除的反向分录，否则重新激活后原分录仍会被误判为已反冲。
     */
    String ACTIVE_REVERSAL_OF_SQL =
            "SELECT reversal_of FROM erp_project_cost WHERE reversal_of IS NOT NULL AND deleted = 0";

    default PageResult<ErpProjectCostDO> selectPage(ProjectCostPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eqIfPresent(ErpProjectCostDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpProjectCostDO::getCostType, reqVO.getCostType())
                .eqIfPresent(ErpProjectCostDO::getCostCodeId, reqVO.getCostCodeId())
                .eqIfPresent(ErpProjectCostDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ErpProjectCostDO::getSourceId, reqVO.getSourceId())
                .eqIfPresent(ErpProjectCostDO::getSourceItemId, reqVO.getSourceItemId())
                .eqIfPresent(ErpProjectCostDO::getDirection, reqVO.getDirection())
                .betweenIfPresent(ErpProjectCostDO::getBusinessDate, reqVO.getBusinessDate())
                .betweenIfPresent(ErpProjectCostDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpProjectCostDO::getId));
    }

    /**
     * 按 6 键查询原业务分录（reversal_of IS NULL）
     *
     * 用于 addCost / addOffsetCost 幂等：同一来源、明细、成本科目、项目、过账版本只允许一条原分录。
     * 注意：不限定 direction，负向退货/冲减原分录同样参与幂等匹配。
     *
     * @param sourceType     来源类型
     * @param sourceId       来源单据编号
     * @param sourceItemId   来源明细编号，0 表示无明细
     * @param costCodeId     成本科目编号，0 表示未指定
     * @param projectId      项目编号
     * @param postingVersion 过账版本
     * @return 原业务分录；不存在时返回 null
     */
    default ErpProjectCostDO selectOriginByKey(String sourceType, Long sourceId, Long sourceItemId,
                                               Long costCodeId, Long projectId, Integer postingVersion) {
        return selectOne(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .eq(ErpProjectCostDO::getCostCodeId, costCodeId)
                .eq(ErpProjectCostDO::getProjectId, projectId)
                .eq(ErpProjectCostDO::getPostingVersion, postingVersion)
                .isNull(ErpProjectCostDO::getReversalOf));
    }

    /**
     * 旧版按来源查询原分录（无 projectId / postingVersion 入参）
     *
     * 兼容历史调用：仅匹配 v0 原分录，不限定 direction，仍排除已被反冲的原分录。
     *
     * @deprecated 请改用 {@link #selectOriginByKey(String, Long, Long, Long, Long, Integer)}
     */
    @Deprecated
    default ErpProjectCostDO selectBySource(String sourceType, Long sourceId,
                                            Long sourceItemId, Long costCodeId) {
        return selectOne(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .eq(ErpProjectCostDO::getCostCodeId, costCodeId)
                .eq(ErpProjectCostDO::getPostingVersion, 0)
                .isNull(ErpProjectCostDO::getReversalOf));
    }

    default Long selectCountByCostCodeId(Long costCodeId) {
        return selectCount(ErpProjectCostDO::getCostCodeId, costCodeId);
    }

    /**
     * 查询指定来源中尚未被反冲的原业务分录（含正向与负向原分录）
     *
     * 反向分录的 reversal_of 指向原分录，因此排除已被任何反向分录指向的原分录即可保证幂等。
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     * @return 未被反冲的原业务分录列表
     */
    default List<ErpProjectCostDO> selectListUnreversedBySource(String sourceType, Long sourceId) {
        return selectList(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .isNull(ErpProjectCostDO::getReversalOf)
                .notInSql(ErpProjectCostDO::getId, ACTIVE_REVERSAL_OF_SQL));
    }

    /**
     * 指定来源是否已存在未反冲的原业务成本
     */
    default boolean existsUnreversedBySource(String sourceType, Long sourceId) {
        return selectCount(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .isNull(ErpProjectCostDO::getReversalOf)
                .notInSql(ErpProjectCostDO::getId, ACTIVE_REVERSAL_OF_SQL)) > 0;
    }

    /**
     * 查询指定来源 + 过账版本中尚未被反冲的原业务分录
     *
     * 用于单据反审核：只反冲审核时写入的那个版本，不能误冲其他版本。
     *
     * @param sourceType     来源类型
     * @param sourceId       来源单据编号
     * @param postingVersion 过账版本
     * @return 未被反冲的原业务分录列表
     */
    default List<ErpProjectCostDO> selectListUnreversedBySource(String sourceType, Long sourceId,
                                                                Integer postingVersion) {
        return selectList(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getPostingVersion, postingVersion)
                .isNull(ErpProjectCostDO::getReversalOf)
                .notInSql(ErpProjectCostDO::getId, ACTIVE_REVERSAL_OF_SQL));
    }

    /**
     * 查询指定来源单据 + 明细中尚未被反冲的原业务分录
     *
     * @param sourceType   来源类型
     * @param sourceId     来源单据编号
     * @param sourceItemId 来源明细编号
     * @return 未被反冲的原业务分录列表
     */
    default List<ErpProjectCostDO> selectListUnreversedBySourceItem(String sourceType, Long sourceId,
                                                                    Long sourceItemId) {
        return selectList(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .isNull(ErpProjectCostDO::getReversalOf)
                .notInSql(ErpProjectCostDO::getId, ACTIVE_REVERSAL_OF_SQL));
    }

    /**
     * 查询指定成本类型下尚未被反冲的原业务分录，可按项目与业务日期过滤
     *
     * 用于单机成本汇总等以项目成本台账为准的统计：反冲分录的 reversal_of 指向原分录，
     * 排除已存在有效反向分录的原分录即可得到当前生效的成本金额（amount 已带正负号）。
     *
     * @param costType  成本类型
     * @param projectId 项目编号，为空统计全部项目
     * @param startDate 业务日期起（含），为空不限
     * @param endDate   业务日期止（含），为空不限
     * @return 尚未被反冲的原业务分录列表
     */
    default List<ErpProjectCostDO> selectListUnreversedByCostType(String costType, Long projectId,
                                                                  LocalDate startDate, LocalDate endDate) {
        LambdaQueryWrapperX<ErpProjectCostDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(ErpProjectCostDO::getCostType, costType)
                .isNull(ErpProjectCostDO::getReversalOf)
                .notInSql(ErpProjectCostDO::getId, ACTIVE_REVERSAL_OF_SQL);
        wrapper.eqIfPresent(ErpProjectCostDO::getProjectId, projectId)
                .geIfPresent(ErpProjectCostDO::getBusinessDate, startDate)
                .leIfPresent(ErpProjectCostDO::getBusinessDate, endDate);
        return selectList(wrapper);
    }

    /**
     * 重新激活指定来源单据 + 明细的成本：逻辑删除其反向分录，使原分录重新成为未反冲
     *
     * 用于付款失败重发前清理上一次的反冲记录，避免唯一索引冲突。
     * 仅删除 reversal_of IS NOT NULL 的反向分录，绝不能误删负向原业务分录。
     *
     * @param sourceType   来源类型
     * @param sourceId     来源单据编号
     * @param sourceItemId 来源明细编号
     * @return 逻辑删除的反向分录行数
     */
    default int reactivateBySourceItem(String sourceType, Long sourceId, Long sourceItemId) {
        return delete(new LambdaQueryWrapper<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .isNotNull(ErpProjectCostDO::getReversalOf));
    }

    /**
     * 重新激活指定原分录的反向分录。
     *
     * 与按来源明细全量重新激活不同，此方法不会误激活同一明细下因项目/科目变更而保留的旧版本。
     *
     * @param originId 原业务分录编号
     * @return 逻辑删除的反向分录行数
     */
    default int reactivateByOriginId(Long originId) {
        return delete(new LambdaQueryWrapper<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getReversalOf, originId));
    }

}
