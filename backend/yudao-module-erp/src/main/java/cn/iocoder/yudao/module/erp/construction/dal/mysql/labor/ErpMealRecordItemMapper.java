package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 餐费统计明细 Mapper
 */
@Mapper
public interface ErpMealRecordItemMapper extends BaseMapperX<ErpMealRecordItemDO> {

    default List<ErpMealRecordItemDO> selectListByRecordId(Long recordId) {
        return selectList(new LambdaQueryWrapperX<ErpMealRecordItemDO>()
                .eq(ErpMealRecordItemDO::getRecordId, recordId)
                .orderByAsc(ErpMealRecordItemDO::getId));
    }

    default List<ErpMealRecordItemDO> selectListByRecordIds(Collection<Long> recordIds) {
        if (CollUtil.isEmpty(recordIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ErpMealRecordItemDO>()
                .in(ErpMealRecordItemDO::getRecordId, recordIds)
                .orderByAsc(ErpMealRecordItemDO::getId));
    }

    default void deleteByRecordId(Long recordId) {
        delete(new LambdaQueryWrapper<ErpMealRecordItemDO>()
                .eq(ErpMealRecordItemDO::getRecordId, recordId));
    }

}
