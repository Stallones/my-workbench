package cn.iocoder.yudao.module.erp.construction.dal.mysql.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.settlement.MachineSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineSettlementDO;
import cn.iocoder.yudao.module.erp.construction.enums.MachineSettlementStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * erp 机械月结 Mapper
 */
@Mapper
public interface ErpMachineSettlementMapper extends BaseMapperX<ErpMachineSettlementDO> {

    default PageResult<ErpMachineSettlementDO> selectPage(MachineSettlementPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpMachineSettlementDO>()
                .likeIfPresent(ErpMachineSettlementDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpMachineSettlementDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(ErpMachineSettlementDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpMachineSettlementDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpMachineSettlementDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpMachineSettlementDO::getSettleDate, reqVO.getSettleDate())
                .orderByDesc(ErpMachineSettlementDO::getId));
    }

    default ErpMachineSettlementDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpMachineSettlementDO::getId, id);
    }

    /**
     * 已过账（已确认/部分付款/已付清）的月结单
     */
    default List<ErpMachineSettlementDO> selectPostedList(Collection<Long> projectIds) {
        LambdaQueryWrapper<ErpMachineSettlementDO> wrapper = new LambdaQueryWrapper<ErpMachineSettlementDO>()
                .in(ErpMachineSettlementDO::getStatus, MachineSettlementStatusEnum.CONFIRMED.getStatus(),
                        MachineSettlementStatusEnum.PARTIAL_PAID.getStatus(),
                        MachineSettlementStatusEnum.PAID.getStatus())
                .orderByAsc(ErpMachineSettlementDO::getId);
        if (projectIds != null && !projectIds.isEmpty()) {
            wrapper.in(ErpMachineSettlementDO::getProjectId, projectIds);
        }
        return selectList(wrapper);
    }

    default List<ErpMachineSettlementDO> selectListByStatuses(Collection<Integer> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<ErpMachineSettlementDO>()
                .in(ErpMachineSettlementDO::getStatus, statuses)
                .orderByAsc(ErpMachineSettlementDO::getId));
    }

}
