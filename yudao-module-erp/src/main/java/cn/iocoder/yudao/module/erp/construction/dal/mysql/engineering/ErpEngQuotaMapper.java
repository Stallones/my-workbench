package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 企业/清单外定额库 Mapper
 */
@Mapper
public interface ErpEngQuotaMapper extends BaseMapperX<ErpEngQuotaDO> {

    default PageResult<ErpEngQuotaDO> selectPage(EngQuotaPageReqVO reqVO) {
        String keyword = reqVO.getKeyword() != null ? reqVO.getKeyword().trim() : null;
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .eqIfPresent(ErpEngQuotaDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpEngQuotaDO::getContractId, reqVO.getContractId())
                .likeIfPresent(ErpEngQuotaDO::getGroupName, reqVO.getGroupName())
                .likeIfPresent(ErpEngQuotaDO::getCode, reqVO.getCode())
                .likeIfPresent(ErpEngQuotaDO::getName, reqVO.getName())
                .likeIfPresent(ErpEngQuotaDO::getCategory, reqVO.getCategory())
                .likeIfPresent(ErpEngQuotaDO::getSpec, reqVO.getSpec())
                .likeIfPresent(ErpEngQuotaDO::getMaterial, reqVO.getMaterial())
                .and(keyword != null && !keyword.isEmpty(),
                        w -> w.like(ErpEngQuotaDO::getCode, keyword)
                                .or().like(ErpEngQuotaDO::getName, keyword)
                                .or().like(ErpEngQuotaDO::getSpec, keyword))
                .eqIfPresent(ErpEngQuotaDO::getStatus, reqVO.getStatus())
                .orderByAsc(ErpEngQuotaDO::getSort)
                .orderByAsc(ErpEngQuotaDO::getCode)
                .orderByDesc(ErpEngQuotaDO::getId));
    }

    /**
     * 同一合同内 (code, spec) 唯一；历史通用定额 contractId = 0。
     */
    default ErpEngQuotaDO selectByContractCodeSpec(Long contractId, String code, String spec) {
        return selectOne(new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .eq(ErpEngQuotaDO::getContractId, contractId)
                .eq(ErpEngQuotaDO::getCode, code)
                .apply("COALESCE(spec, '') = {0}", spec));
    }

    /**
     * 启用状态的定额精简列表，供变更/返工/计量选价弹窗检索。
     * 优先返回当前项目+合同的定额；含历史通用定额（project_id = 0, contract_id = 0）。
     */
    default List<ErpEngQuotaDO> selectSimpleList(Long projectId, Long contractId, String keyword) {
        return selectList(buildSimpleListQuery(projectId, contractId, keyword));
    }

    static LambdaQueryWrapperX<ErpEngQuotaDO> buildSimpleListQuery(Long projectId, Long contractId, String keyword) {
        String trimmed = keyword != null ? keyword.trim() : null;
        boolean hasProject = projectId != null && projectId > 0;
        boolean hasContract = contractId != null && contractId > 0;
        LambdaQueryWrapperX<ErpEngQuotaDO> wrapper = new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .eq(ErpEngQuotaDO::getStatus, CommonStatusEnum.ENABLE.getStatus());
        if (hasProject && hasContract) {
            wrapper.and(w -> w
                    .nested(w1 -> w1.eq(ErpEngQuotaDO::getProjectId, projectId)
                            .eq(ErpEngQuotaDO::getContractId, contractId))
                    .or(w2 -> w2.eq(ErpEngQuotaDO::getProjectId, 0L)
                            .eq(ErpEngQuotaDO::getContractId, 0L)));
        } else if (hasProject) {
            wrapper.and(w -> w.eq(ErpEngQuotaDO::getProjectId, projectId)
                    .or().eq(ErpEngQuotaDO::getProjectId, 0L));
        } else if (hasContract) {
            wrapper.and(w -> w.eq(ErpEngQuotaDO::getContractId, contractId)
                    .or().eq(ErpEngQuotaDO::getContractId, 0L));
        }
        wrapper.and(trimmed != null && !trimmed.isEmpty(),
                        w -> w.like(ErpEngQuotaDO::getCode, trimmed)
                                .or().like(ErpEngQuotaDO::getName, trimmed)
                                .or().like(ErpEngQuotaDO::getSpec, trimmed))
                .orderByAsc(ErpEngQuotaDO::getGroupName)
                .orderByAsc(ErpEngQuotaDO::getSort)
                .orderByAsc(ErpEngQuotaDO::getCode)
                .orderByAsc(ErpEngQuotaDO::getId);
        return wrapper;
    }

    default ErpEngQuotaDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpEngQuotaDO::getId, id);
    }

    default List<ErpEngQuotaDO> selectListByIds(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectBatchIds(ids);
    }

    /**
     * 按 id 升序锁定定额行，供计量审定/作废累计 measured_* 使用，避免死锁。
     */
    default List<ErpEngQuotaDO> selectListByIdsForUpdate(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectListForUpdate(new LambdaQueryWrapperX<ErpEngQuotaDO>()
                .in(ErpEngQuotaDO::getId, ids)
                .orderByAsc(ErpEngQuotaDO::getId));
    }

}
