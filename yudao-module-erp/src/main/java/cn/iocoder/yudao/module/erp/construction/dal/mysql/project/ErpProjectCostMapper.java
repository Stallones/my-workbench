package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 项目成本台账 Mapper
 */
@Mapper
public interface ErpProjectCostMapper extends BaseMapperX<ErpProjectCostDO> {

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

    default ErpProjectCostDO selectBySource(String sourceType, Long sourceId,
                                                  Long sourceItemId, Long costCodeId) {
        return selectOne(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .eq(ErpProjectCostDO::getCostCodeId, costCodeId)
                .eq(ErpProjectCostDO::getDirection, 1)
                // 已反冲的正向成本不再视为已入账，允许失败重发后重新入账
                .notInSql(ErpProjectCostDO::getId,
                        "SELECT reversal_of FROM erp_project_cost "
                                + "WHERE reversal_of IS NOT NULL AND deleted = 0"));
    }

    default Long selectCountByCostCodeId(Long costCodeId) {
        return selectCount(ErpProjectCostDO::getCostCodeId, costCodeId);
    }

    /**
     * 查询指定来源中尚未被反冲的正向成本
     *
     * 反向分录的 reversal_of 指向原成本，因此排除已被任何反向分录指向的正向成本即可保证幂等。
     *
     * @param sourceType 来源类型
     * @param sourceId   来源单据编号
     * @return 未被反冲的正向成本列表
     */
    default List<ErpProjectCostDO> selectListUnreversedBySource(String sourceType, Long sourceId) {
        return selectList(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getDirection, 1)
                .notInSql(ErpProjectCostDO::getId,
                        "SELECT reversal_of FROM erp_project_cost "
                                + "WHERE reversal_of IS NOT NULL AND deleted = 0"));
    }

    /**
     * 查询指定来源单据 + 明细中尚未被反冲的正向成本
     *
     * @param sourceType   来源类型
     * @param sourceId     来源单据编号
     * @param sourceItemId 来源明细编号
     * @return 未被反冲的正向成本列表
     */
    default List<ErpProjectCostDO> selectListUnreversedBySourceItem(String sourceType, Long sourceId,
                                                                         Long sourceItemId) {
        return selectList(new LambdaQueryWrapperX<ErpProjectCostDO>()
                .eq(ErpProjectCostDO::getSourceType, sourceType)
                .eq(ErpProjectCostDO::getSourceId, sourceId)
                .eq(ErpProjectCostDO::getSourceItemId, sourceItemId)
                .eq(ErpProjectCostDO::getDirection, 1)
                .notInSql(ErpProjectCostDO::getId,
                        "SELECT reversal_of FROM erp_project_cost "
                                + "WHERE reversal_of IS NOT NULL AND deleted = 0"));
    }

    /**
     * 重新激活指定来源单据 + 明细的成本：逻辑删除其反向分录，使原正向成本重新成为未反冲
     *
     * 用于付款失败重发前清理上一次的反冲记录，避免唯一索引冲突。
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
                .eq(ErpProjectCostDO::getDirection, -1));
    }

}
