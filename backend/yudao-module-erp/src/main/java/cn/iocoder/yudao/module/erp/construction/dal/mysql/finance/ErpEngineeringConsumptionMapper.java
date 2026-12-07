package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpEngineeringConsumptionDO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpConsumptionPageReqVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 工程量消耗 Mapper
 */
@Mapper
public interface ErpEngineeringConsumptionMapper extends BaseMapperX<ErpEngineeringConsumptionDO> {

    default PageResult<ErpEngineeringConsumptionDO> selectPage(ErpConsumptionPageReqVO reqVO) {
        Long effectiveItemId = reqVO.getItemId() != null ? reqVO.getItemId() : reqVO.getBoqItemId();
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eqIfPresent(ErpEngineeringConsumptionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpEngineeringConsumptionDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ErpEngineeringConsumptionDO::getSourceId, reqVO.getSourceId())
                .eqIfPresent(ErpEngineeringConsumptionDO::getItemSource, reqVO.getItemSource())
                .eqIfPresent(ErpEngineeringConsumptionDO::getItemId, effectiveItemId)
                .eqIfPresent(ErpEngineeringConsumptionDO::getOwnerType, reqVO.getOwnerType())
                .eqIfPresent(ErpEngineeringConsumptionDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpEngineeringConsumptionDO::getId));
    }

    default List<ErpEngineeringConsumptionDO> selectListBySource(String sourceType, Long sourceId) {
        return selectList(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getSourceType, sourceType)
                .eq(ErpEngineeringConsumptionDO::getSourceId, sourceId)
                .orderByAsc(ErpEngineeringConsumptionDO::getId));
    }

    default List<ErpEngineeringConsumptionDO> selectListBySourceForUpdate(String sourceType, Long sourceId) {
        return selectListForUpdate(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getSourceType, sourceType)
                .eq(ErpEngineeringConsumptionDO::getSourceId, sourceId)
                .orderByAsc(ErpEngineeringConsumptionDO::getId));
    }

    default List<ErpEngineeringConsumptionDO> selectActiveListBySourceItem(String sourceType, Long sourceItemId) {
        return selectList(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getSourceType, sourceType)
                .eq(ErpEngineeringConsumptionDO::getSourceItemId, sourceItemId)
                .ne(ErpEngineeringConsumptionDO::getStatus, 40)
                .orderByAsc(ErpEngineeringConsumptionDO::getId));
    }

    default long selectCountActiveByBoqItemId(Long boqItemId) {
        return selectCount(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getBoqItemId, boqItemId)
                .ne(ErpEngineeringConsumptionDO::getStatus, 40));
    }

    default long selectCountActiveByItemKey(String itemSource, Long itemId) {
        return selectCount(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getItemSource, itemSource)
                .eq(ErpEngineeringConsumptionDO::getItemId, itemId)
                .ne(ErpEngineeringConsumptionDO::getStatus, 40));
    }

    default void deleteBySource(String sourceType, Long sourceId) {
        delete(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getSourceType, sourceType)
                .eq(ErpEngineeringConsumptionDO::getSourceId, sourceId));
    }

    default List<ErpEngineeringConsumptionDO> selectListBySourceIds(String sourceType, Collection<Long> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngineeringConsumptionDO>()
                .eq(ErpEngineeringConsumptionDO::getSourceType, sourceType)
                .in(ErpEngineeringConsumptionDO::getSourceId, sourceIds)
                .orderByAsc(ErpEngineeringConsumptionDO::getId));
    }

}
