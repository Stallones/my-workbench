package cn.iocoder.yudao.module.erp.construction.dal.mysql.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.enums.MachineShiftStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * erp 机械台班 Mapper
 */
@Mapper
public interface ErpMachineShiftMapper extends BaseMapperX<ErpMachineShiftDO> {

    default PageResult<ErpMachineShiftDO> selectPage(MachineShiftPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpMachineShiftDO> wrapper = new LambdaQueryWrapperX<ErpMachineShiftDO>()
                .eqIfPresent(ErpMachineShiftDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpMachineShiftDO::getMachineId, reqVO.getMachineId())
                .eqIfPresent(ErpMachineShiftDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(ErpMachineShiftDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpMachineShiftDO::getPeriodYm, reqVO.getPeriodYm())
                .betweenIfPresent(ErpMachineShiftDO::getWorkDate, reqVO.getWorkDate())
                .eqIfPresent(ErpMachineShiftDO::getStatus, reqVO.getStatus());
        if (Boolean.TRUE.equals(reqVO.getSettled())) {
            wrapper.isNotNull(ErpMachineShiftDO::getSettlementId);
        } else if (Boolean.FALSE.equals(reqVO.getSettled())) {
            wrapper.isNull(ErpMachineShiftDO::getSettlementId);
        }
        return selectPage(reqVO, wrapper.orderByDesc(ErpMachineShiftDO::getWorkDate)
                .orderByDesc(ErpMachineShiftDO::getId));
    }

    default ErpMachineShiftDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpMachineShiftDO::getId, id);
    }

    /**
     * 统计租赁合同被台班引用的次数（用于合同删除/关键字段变更保护）
     */
    default Long selectCountByContractId(Long contractId) {
        return selectCount(ErpMachineShiftDO::getContractId, contractId);
    }

    /**
     * 待结算台班池：已确认、未被月结占用
     */
    default List<ErpMachineShiftDO> selectUnsettleList(Long supplierId, Long projectId, String periodYm) {
        return selectList(new LambdaQueryWrapperX<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getSupplierId, supplierId)
                .eqIfPresent(ErpMachineShiftDO::getProjectId, projectId)
                .eqIfPresent(ErpMachineShiftDO::getPeriodYm, periodYm)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .orderByAsc(ErpMachineShiftDO::getWorkDate)
                .orderByAsc(ErpMachineShiftDO::getId));
    }

    /**
     * 应收/应付池使用的已确认且未被月结占用的台班
     */
    default List<ErpMachineShiftDO> selectPayableList(Long projectId) {
        LambdaQueryWrapperX<ErpMachineShiftDO> wrapper = new LambdaQueryWrapperX<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .eqIfPresent(ErpMachineShiftDO::getProjectId, projectId);
        wrapper.isNull(ErpMachineShiftDO::getSettlementId)
                .orderByDesc(ErpMachineShiftDO::getWorkDate)
                .orderByDesc(ErpMachineShiftDO::getId);
        return selectList(wrapper);
    }

    /**
     * 同机同日未作废台班（用于累计天数校验，含草稿和已确认）
     */
    default List<ErpMachineShiftDO> selectListByMachineAndDate(Long machineId, LocalDate workDate) {
        return selectList(new LambdaQueryWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getMachineId, machineId)
                .eq(ErpMachineShiftDO::getWorkDate, workDate)
                .ne(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.VOID.getStatus()));
    }

    default Long selectCountByMachineId(Long machineId) {
        return selectCount(ErpMachineShiftDO::getMachineId, machineId);
    }

    default List<ErpMachineShiftDO> selectListBySettlementId(Long settlementId) {
        return selectList(new LambdaQueryWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getSettlementId, settlementId)
                .orderByAsc(ErpMachineShiftDO::getId));
    }

    default List<ErpMachineShiftDO> selectListByIdsForUpdate(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<ErpMachineShiftDO>()
                .in(ErpMachineShiftDO::getId, ids)
                .orderByAsc(ErpMachineShiftDO::getId)
                .last("FOR UPDATE"));
    }

    /**
     * 原子占用台班：仅已确认且未被其他月结占用的台班可抢锁
     *
     * @return 影响行数，必须为 1
     */
    default int lockForSettlement(Long id, Long settlementId, Long supplierId) {
        return update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, id)
                .eq(ErpMachineShiftDO::getStatus, MachineShiftStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpMachineShiftDO::getSettlementId)
                .eq(ErpMachineShiftDO::getSupplierId, supplierId)
                .set(ErpMachineShiftDO::getSettlementId, settlementId));
    }

    /**
     * 释放单个台班占用
     */
    default int releaseSettlement(Long id, Long settlementId) {
        return update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getId, id)
                .eq(ErpMachineShiftDO::getSettlementId, settlementId)
                .set(ErpMachineShiftDO::getSettlementId, null));
    }

    /**
     * 释放某月结单占用的全部台班
     */
    default int releaseBySettlementId(Long settlementId) {
        return update(null, new LambdaUpdateWrapper<ErpMachineShiftDO>()
                .eq(ErpMachineShiftDO::getSettlementId, settlementId)
                .set(ErpMachineShiftDO::getSettlementId, null));
    }

}
