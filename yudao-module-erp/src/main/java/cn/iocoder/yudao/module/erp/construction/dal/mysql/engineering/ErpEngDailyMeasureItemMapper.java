package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 每日计量明细 Mapper
 */
@Mapper
public interface ErpEngDailyMeasureItemMapper extends BaseMapperX<ErpEngDailyMeasureItemDO> {

    default List<ErpEngDailyMeasureItemDO> selectListByDailyMeasureId(Long dailyMeasureId) {
        return selectList(new LambdaQueryWrapperX<ErpEngDailyMeasureItemDO>()
                .eq(ErpEngDailyMeasureItemDO::getDailyMeasureId, dailyMeasureId)
                .orderByAsc(ErpEngDailyMeasureItemDO::getId));
    }

    default List<ErpEngDailyMeasureItemDO> selectListByDailyMeasureIds(Collection<Long> dailyMeasureIds) {
        if (dailyMeasureIds == null || dailyMeasureIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngDailyMeasureItemDO>()
                .in(ErpEngDailyMeasureItemDO::getDailyMeasureId, dailyMeasureIds)
                .orderByAsc(ErpEngDailyMeasureItemDO::getDailyMeasureId)
                .orderByAsc(ErpEngDailyMeasureItemDO::getId));
    }

    default void deleteByDailyMeasureId(Long dailyMeasureId) {
        delete(new LambdaQueryWrapper<ErpEngDailyMeasureItemDO>()
                .eq(ErpEngDailyMeasureItemDO::getDailyMeasureId, dailyMeasureId));
    }

}
