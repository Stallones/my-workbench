package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderWorkerDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 每日签证可选工人明细 Mapper
 */
@Mapper
public interface ErpEngChangeOrderWorkerMapper extends BaseMapperX<ErpEngChangeOrderWorkerDO> {

    default List<ErpEngChangeOrderWorkerDO> selectListByChangeOrderId(Long changeOrderId) {
        return selectList(new LambdaQueryWrapperX<ErpEngChangeOrderWorkerDO>()
                .eq(ErpEngChangeOrderWorkerDO::getChangeOrderId, changeOrderId)
                .orderByAsc(ErpEngChangeOrderWorkerDO::getId));
    }

    default List<ErpEngChangeOrderWorkerDO> selectListByChangeOrderIds(Collection<Long> changeOrderIds) {
        if (changeOrderIds == null || changeOrderIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpEngChangeOrderWorkerDO>()
                .in(ErpEngChangeOrderWorkerDO::getChangeOrderId, changeOrderIds)
                .orderByAsc(ErpEngChangeOrderWorkerDO::getChangeOrderId)
                .orderByAsc(ErpEngChangeOrderWorkerDO::getId));
    }

    default void deleteByChangeOrderId(Long changeOrderId) {
        delete(new LambdaQueryWrapper<ErpEngChangeOrderWorkerDO>()
                .eq(ErpEngChangeOrderWorkerDO::getChangeOrderId, changeOrderId));
    }

}
