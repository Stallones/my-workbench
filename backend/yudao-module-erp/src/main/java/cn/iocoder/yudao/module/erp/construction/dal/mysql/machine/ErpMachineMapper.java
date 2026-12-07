package cn.iocoder.yudao.module.erp.construction.dal.mysql.machine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 机械档案 Mapper
 */
@Mapper
public interface ErpMachineMapper extends BaseMapperX<ErpMachineDO> {

    default PageResult<ErpMachineDO> selectPage(MachinePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpMachineDO>()
                .likeIfPresent(ErpMachineDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpMachineDO::getName, reqVO.getName())
                .likeIfPresent(ErpMachineDO::getPlateOrSerial, reqVO.getPlateOrSerial())
                .eqIfPresent(ErpMachineDO::getOwnershipType, reqVO.getOwnershipType())
                .eqIfPresent(ErpMachineDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(ErpMachineDO::getFuelIncluded, reqVO.getFuelIncluded())
                .eqIfPresent(ErpMachineDO::getRepairIncluded, reqVO.getRepairIncluded())
                .eqIfPresent(ErpMachineDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpMachineDO::getId));
    }

    default ErpMachineDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpMachineDO::getId, id);
    }

    default List<ErpMachineDO> selectSimpleList(String ownershipType, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpMachineDO>()
                .eqIfPresent(ErpMachineDO::getOwnershipType, ownershipType)
                .eqIfPresent(ErpMachineDO::getStatus, status)
                .orderByAsc(ErpMachineDO::getName)
                .orderByAsc(ErpMachineDO::getId));
    }

}
