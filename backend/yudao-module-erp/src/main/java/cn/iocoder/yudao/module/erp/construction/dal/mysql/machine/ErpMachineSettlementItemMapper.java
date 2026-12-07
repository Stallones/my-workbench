package cn.iocoder.yudao.module.erp.construction.dal.mysql.machine;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 机械月结明细 Mapper
 */
@Mapper
public interface ErpMachineSettlementItemMapper extends BaseMapperX<ErpMachineSettlementItemDO> {

    default List<ErpMachineSettlementItemDO> selectListBySettlementId(Long settlementId) {
        return selectList(new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                .eq(ErpMachineSettlementItemDO::getSettlementId, settlementId)
                .orderByAsc(ErpMachineSettlementItemDO::getId));
    }

    default List<ErpMachineSettlementItemDO> selectListBySettlementIds(Collection<Long> settlementIds) {
        if (settlementIds == null || settlementIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                .in(ErpMachineSettlementItemDO::getSettlementId, settlementIds)
                .orderByAsc(ErpMachineSettlementItemDO::getId));
    }

    default List<ErpMachineSettlementItemDO> selectActiveListBySettlementId(Long settlementId) {
        return selectList(new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                .eq(ErpMachineSettlementItemDO::getSettlementId, settlementId)
                .eq(ErpMachineSettlementItemDO::getIsActive, 1)
                .orderByAsc(ErpMachineSettlementItemDO::getId));
    }

    /**
     * 整单作废：明细不删行，仅置 isActive = 0 释放台班占坑锁
     */
    default int deactivateBySettlementId(Long settlementId) {
        return update(null, new LambdaUpdateWrapper<ErpMachineSettlementItemDO>()
                .eq(ErpMachineSettlementItemDO::getSettlementId, settlementId)
                .eq(ErpMachineSettlementItemDO::getIsActive, 1)
                .set(ErpMachineSettlementItemDO::getIsActive, 0));
    }

    default int deleteBySettlementId(Long settlementId) {
        return delete(new LambdaQueryWrapper<ErpMachineSettlementItemDO>()
                .eq(ErpMachineSettlementItemDO::getSettlementId, settlementId));
    }

    default Long selectCountByMachineId(Long machineId) {
        return selectCount(ErpMachineSettlementItemDO::getMachineId, machineId);
    }

}
