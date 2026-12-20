package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 统一口径计价清单 Mapper
 */
@Mapper
public interface ErpPricingItemMapper extends BaseMapperX<ErpPricingItemDO> {

    default PageResult<ErpPricingItemDO> selectPage(PricingItemPageReqVO reqVO) {
        String keyword = reqVO.getKeyword() != null ? reqVO.getKeyword().trim() : null;
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eqIfPresent(ErpPricingItemDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpPricingItemDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpPricingItemDO::getScopeType, reqVO.getScopeType())
                .eqIfPresent(ErpPricingItemDO::getSpecMode, reqVO.getSpecMode())
                .eqIfPresent(ErpPricingItemDO::getCategory, reqVO.getCategory())
                .likeIfPresent(ErpPricingItemDO::getCode, reqVO.getCode())
                .eqIfPresent(ErpPricingItemDO::getName, reqVO.getName())
                .eqIfPresent(ErpPricingItemDO::getMaterial, reqVO.getMaterial())
                .eqIfPresent(ErpPricingItemDO::getMaterialGrade, reqVO.getMaterialGrade())
                .eqIfPresent(ErpPricingItemDO::getConnMethod, reqVO.getConnMethod())
                .eqIfPresent(ErpPricingItemDO::getDn, reqVO.getDn())
                .eqIfPresent(ErpPricingItemDO::getStatus, reqVO.getStatus())
                .and(keyword != null && !keyword.isEmpty(),
                        w -> w.like(ErpPricingItemDO::getCode, keyword)
                                .or().like(ErpPricingItemDO::getName, keyword)
                                .or().like(ErpPricingItemDO::getDescription, keyword)
                                .or().like(ErpPricingItemDO::getMaterial, keyword)
                                .or().like(ErpPricingItemDO::getMaterialGrade, keyword)
                                .or().like(ErpPricingItemDO::getConnMethod, keyword)
                                .or().like(ErpPricingItemDO::getDn, keyword))
                .orderByAsc(ErpPricingItemDO::getScopeType)
                .orderByAsc(ErpPricingItemDO::getCode)
                .orderByAsc(ErpPricingItemDO::getId));
    }

    default List<ErpPricingItemDO> selectSimpleList(Long projectId, Long contractId,
                                                  String scopeType, String category, String keyword) {
        String trimmed = keyword != null ? keyword.trim() : null;
        boolean hasProject = projectId != null && projectId > 0;
        boolean hasContract = contractId != null && contractId > 0;
        LambdaQueryWrapperX<ErpPricingItemDO> wrapper = new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eq(ErpPricingItemDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .eqIfPresent(ErpPricingItemDO::getScopeType, scopeType)
                .eqIfPresent(ErpPricingItemDO::getCategory, category);
        if (hasProject && hasContract) {
            wrapper.and(w -> w
                    .nested(w1 -> w1.eq(ErpPricingItemDO::getProjectId, projectId)
                            .eq(ErpPricingItemDO::getContractId, contractId))
                    .or(w2 -> w2.eq(ErpPricingItemDO::getProjectId, 0L)
                            .eq(ErpPricingItemDO::getContractId, 0L)));
        } else if (hasProject) {
            wrapper.and(w -> w.eq(ErpPricingItemDO::getProjectId, projectId)
                    .or().eq(ErpPricingItemDO::getProjectId, 0L));
        } else if (hasContract) {
            wrapper.and(w -> w.eq(ErpPricingItemDO::getContractId, contractId)
                    .or().eq(ErpPricingItemDO::getContractId, 0L));
        }
        wrapper.and(trimmed != null && !trimmed.isEmpty(),
                        w -> w.like(ErpPricingItemDO::getCode, trimmed)
                                .or().like(ErpPricingItemDO::getName, trimmed)
                                .or().like(ErpPricingItemDO::getDescription, trimmed)
                                .or().like(ErpPricingItemDO::getMaterial, trimmed)
                                .or().like(ErpPricingItemDO::getConnMethod, trimmed)
                                .or().like(ErpPricingItemDO::getDn, trimmed))
                .orderByAsc(ErpPricingItemDO::getScopeType)
                .orderByAsc(ErpPricingItemDO::getCode)
                .orderByAsc(ErpPricingItemDO::getId);
        return selectList(wrapper);
    }

    default List<ErpPricingItemDO> selectListForFilterOptions(Long projectId, Long contractId,
                                                            String scopeType, String specMode, String category) {
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eqIfPresent(ErpPricingItemDO::getProjectId, projectId)
                .eqIfPresent(ErpPricingItemDO::getContractId, contractId)
                .eqIfPresent(ErpPricingItemDO::getScopeType, scopeType)
                .eqIfPresent(ErpPricingItemDO::getSpecMode, specMode)
                .eqIfPresent(ErpPricingItemDO::getCategory, category)
                .select(ErpPricingItemDO::getCategory, ErpPricingItemDO::getName,
                        ErpPricingItemDO::getMaterial, ErpPricingItemDO::getMaterialGrade,
                        ErpPricingItemDO::getConnMethod, ErpPricingItemDO::getDn));
    }

    default List<ErpPricingItemDO> selectListForCategoryCounts() {
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .select(ErpPricingItemDO::getProjectId,
                        ErpPricingItemDO::getContractId,
                        ErpPricingItemDO::getCategory));
    }

    default List<ErpPricingItemDO> selectListForFacets(Long projectId, Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eqIfPresent(ErpPricingItemDO::getProjectId, projectId)
                .eqIfPresent(ErpPricingItemDO::getContractId, contractId)
                .orderByAsc(ErpPricingItemDO::getScopeType)
                .orderByAsc(ErpPricingItemDO::getCode)
                .orderByAsc(ErpPricingItemDO::getId)
                .select(ErpPricingItemDO::getScopeType,
                        ErpPricingItemDO::getSpecMode,
                        ErpPricingItemDO::getCategory,
                        ErpPricingItemDO::getCode,
                        ErpPricingItemDO::getName,
                        ErpPricingItemDO::getMaterial,
                        ErpPricingItemDO::getMaterialGrade,
                        ErpPricingItemDO::getConnMethod,
                        ErpPricingItemDO::getDn));
    }

    default List<ErpPricingItemDO> selectListByContractStandardSpec(Long contractId, String category,
                                                                    String name, String material,
                                                                    String materialGrade, String connMethod,
                                                                    String dn) {
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eq(ErpPricingItemDO::getContractId, contractId)
                .eq(ErpPricingItemDO::getSpecMode, "STANDARD")
                .eq(ErpPricingItemDO::getCategory, category)
                .eq(ErpPricingItemDO::getName, name)
                .eq(ErpPricingItemDO::getMaterial, material)
                .eq(ErpPricingItemDO::getMaterialGrade, materialGrade)
                .eq(ErpPricingItemDO::getConnMethod, connMethod)
                .eq(ErpPricingItemDO::getDn, dn)
                .orderByAsc(ErpPricingItemDO::getScopeType)
                .orderByAsc(ErpPricingItemDO::getCode)
                .orderByAsc(ErpPricingItemDO::getId));
    }

    default List<ErpPricingItemDO> selectListByContractId(Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eq(ErpPricingItemDO::getContractId, contractId));
    }

    default ErpPricingItemDO selectByScopeCodeDesc(Long contractId, String scopeType, String code, String description) {
        return selectOne(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eq(ErpPricingItemDO::getContractId, contractId)
                .eq(ErpPricingItemDO::getScopeType, scopeType)
                .eq(ErpPricingItemDO::getCode, code)
                .apply("COALESCE(description, '') = {0}", description != null ? description : ""));
    }

    default ErpPricingItemDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpPricingItemDO::getId, id);
    }

    default List<ErpPricingItemDO> selectListByIdsForUpdate(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectListForUpdate(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .in(ErpPricingItemDO::getId, ids)
                .orderByAsc(ErpPricingItemDO::getId));
    }

    default List<ErpPricingItemDO> selectListByProjectKeyword(Long projectId, String keyword) {
        String trimmed = keyword != null ? keyword.trim() : null;
        return selectList(new LambdaQueryWrapperX<ErpPricingItemDO>()
                .eqIfPresent(ErpPricingItemDO::getProjectId, projectId)
                .and(trimmed != null && !trimmed.isEmpty(), w -> w
                        .like(ErpPricingItemDO::getCode, trimmed)
                        .or().like(ErpPricingItemDO::getName, trimmed)
                        .or().like(ErpPricingItemDO::getDescription, trimmed)
                        .or().like(ErpPricingItemDO::getMaterial, trimmed)
                        .or().like(ErpPricingItemDO::getMaterialGrade, trimmed)
                        .or().like(ErpPricingItemDO::getConnMethod, trimmed)
                        .or().like(ErpPricingItemDO::getDn, trimmed))
                .select(ErpPricingItemDO::getId));
    }

}
