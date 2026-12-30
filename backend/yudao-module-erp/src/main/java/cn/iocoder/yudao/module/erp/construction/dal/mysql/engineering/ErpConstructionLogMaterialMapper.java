package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpConstructionLogMaterialDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 施工日志材料汇总快照 Mapper
 */
@Mapper
public interface ErpConstructionLogMaterialMapper extends BaseMapperX<ErpConstructionLogMaterialDO> {

    default List<ErpConstructionLogMaterialDO> selectListByLogId(Long logId) {
        if (logId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpConstructionLogMaterialDO>()
                .eq(ErpConstructionLogMaterialDO::getLogId, logId)
                .orderByAsc(ErpConstructionLogMaterialDO::getSortOrder)
                .orderByAsc(ErpConstructionLogMaterialDO::getId));
    }

    default List<ErpConstructionLogMaterialDO> selectListByLogIds(Collection<Long> logIds) {
        if (CollUtil.isEmpty(logIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpConstructionLogMaterialDO>()
                .in(ErpConstructionLogMaterialDO::getLogId, logIds)
                .orderByAsc(ErpConstructionLogMaterialDO::getLogId)
                .orderByAsc(ErpConstructionLogMaterialDO::getSortOrder)
                .orderByAsc(ErpConstructionLogMaterialDO::getId));
    }

    default int deleteByLogId(Long logId) {
        return delete(ErpConstructionLogMaterialDO::getLogId, logId);
    }

    default long selectCountBySourceStockInId(Long stockInId) {
        if (stockInId == null) {
            return 0L;
        }
        return selectCount(new LambdaQueryWrapperX<ErpConstructionLogMaterialDO>()
                .eq(ErpConstructionLogMaterialDO::getSourceBillType, "OWNER_SUPPLIED_IN")
                .eq(ErpConstructionLogMaterialDO::getSourceStockInId, stockInId));
    }

    default long selectCountBySourceStockInItemIds(Collection<Long> stockInItemIds) {
        if (CollUtil.isEmpty(stockInItemIds)) {
            return 0L;
        }
        return selectCount(new LambdaQueryWrapperX<ErpConstructionLogMaterialDO>()
                .eq(ErpConstructionLogMaterialDO::getSourceBillType, "OWNER_SUPPLIED_IN")
                .in(ErpConstructionLogMaterialDO::getSourceStockInItemId, stockInItemIds));
    }

}
