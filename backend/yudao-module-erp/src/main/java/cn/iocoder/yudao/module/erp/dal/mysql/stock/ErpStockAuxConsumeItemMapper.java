package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface ErpStockAuxConsumeItemMapper extends BaseMapperX<ErpStockAuxConsumeItemDO> {

    default int deleteByConsumeId(Long consumeId) {
        return delete(new LambdaQueryWrapper<ErpStockAuxConsumeItemDO>()
                .eq(ErpStockAuxConsumeItemDO::getConsumeId, consumeId));
    }

    default List<ErpStockAuxConsumeItemDO> selectListByConsumeId(Long consumeId) {
        return selectList(ErpStockAuxConsumeItemDO::getConsumeId, consumeId);
    }

    default List<ErpStockAuxConsumeItemDO> selectListByConsumeIds(Collection<Long> consumeIds) {
        if (consumeIds == null || consumeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<ErpStockAuxConsumeItemDO>()
                .in(ErpStockAuxConsumeItemDO::getConsumeId, consumeIds)
                .orderByAsc(ErpStockAuxConsumeItemDO::getId));
    }

    default long selectCountByCatalogId(Long catalogId) {
        return selectCount(ErpStockAuxConsumeItemDO::getCatalogId, catalogId);
    }

}
