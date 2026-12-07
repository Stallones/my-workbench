package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 报销明细 Mapper
 */
@Mapper
public interface ErpFinReimburseItemMapper extends BaseMapperX<ErpFinReimburseItemDO> {

    default List<ErpFinReimburseItemDO> selectListByReimburseId(Long reimburseId) {
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseItemDO>()
                .eq(ErpFinReimburseItemDO::getReimburseId, reimburseId)
                .orderByAsc(ErpFinReimburseItemDO::getId));
    }

    default List<ErpFinReimburseItemDO> selectListByReimburseIds(Collection<Long> reimburseIds) {
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseItemDO>()
                .in(ErpFinReimburseItemDO::getReimburseId, reimburseIds)
                .orderByAsc(ErpFinReimburseItemDO::getReimburseId)
                .orderByAsc(ErpFinReimburseItemDO::getId));
    }

    /**
     * 逻辑删除指定报销单的全部明细
     *
     * @param reimburseId 报销单编号
     */
    default void deleteByReimburseId(Long reimburseId) {
        delete(new LambdaQueryWrapper<ErpFinReimburseItemDO>()
                .eq(ErpFinReimburseItemDO::getReimburseId, reimburseId));
    }

    default Long selectCountByMachineId(Long machineId) {
        return selectCount(ErpFinReimburseItemDO::getMachineId, machineId);
    }

    default List<ErpFinReimburseItemDO> selectListByMachineIds(Collection<Long> machineIds) {
        if (machineIds == null || machineIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ErpFinReimburseItemDO>()
                .in(ErpFinReimburseItemDO::getMachineId, machineIds)
                .orderByAsc(ErpFinReimburseItemDO::getId));
    }

}
