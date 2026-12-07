package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 返工单 Mapper
 */
@Mapper
public interface ErpEngReworkMapper extends BaseMapperX<ErpEngReworkDO> {

    default PageResult<ErpEngReworkDO> selectPage(EngReworkPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpEngReworkDO> wrapper = new LambdaQueryWrapperX<ErpEngReworkDO>()
                .likeIfPresent(ErpEngReworkDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpEngReworkDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpEngReworkDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpEngReworkDO::getLiabilityType, reqVO.getLiabilityType())
                .eqIfPresent(ErpEngReworkDO::getSupplierId, reqVO.getSupplierId())
                .likeIfPresent(ErpEngReworkDO::getTitle, reqVO.getTitle())
                .eqIfPresent(ErpEngReworkDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpEngReworkDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpEngReworkDO::getOccurDate, reqVO.getOccurDate());
        if (Boolean.TRUE.equals(reqVO.getMeasured())) {
            wrapper.isNotNull(ErpEngReworkDO::getMeasurementId);
        } else if (Boolean.FALSE.equals(reqVO.getMeasured())) {
            wrapper.isNull(ErpEngReworkDO::getMeasurementId);
        }
        return selectPage(reqVO, wrapper.orderByDesc(ErpEngReworkDO::getId));
    }

    default ErpEngReworkDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpEngReworkDO::getId, id);
    }

    /**
     * 甲方原因待计量池：仅 liability_type='OWNER'、已确认且未被占用
     */
    default List<ErpEngReworkDO> selectUnmeasuredOwnerList(Long contractId, Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpEngReworkDO>()
                .eqIfPresent(ErpEngReworkDO::getContractId, contractId)
                .eqIfPresent(ErpEngReworkDO::getProjectId, projectId)
                .eq(ErpEngReworkDO::getLiabilityType, EngReworkLiabilityEnum.OWNER.getType())
                .eq(ErpEngReworkDO::getStatus, EngReworkStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngReworkDO::getMeasurementId)
                .orderByAsc(ErpEngReworkDO::getOccurDate)
                .orderByAsc(ErpEngReworkDO::getId));
    }

    /**
     * 原子抢占甲方原因返工单：额外要求 liability_type='OWNER'
     *
     * @return 影响行数，必须为 1
     */
    default int claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        return update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getId, id)
                .eq(ErpEngReworkDO::getStatus, EngReworkStatusEnum.CONFIRMED.getStatus())
                .eq(ErpEngReworkDO::getLiabilityType, EngReworkLiabilityEnum.OWNER.getType())
                .isNull(ErpEngReworkDO::getMeasurementId)
                .eq(ErpEngReworkDO::getContractId, contractId)
                .eq(ErpEngReworkDO::getProjectId, projectId)
                .set(ErpEngReworkDO::getMeasurementId, measurementId));
    }

    /**
     * 释放某计量单占用的全部返工单
     */
    default int releaseForMeasurement(Long measurementId) {
        return update(null, new LambdaUpdateWrapper<ErpEngReworkDO>()
                .eq(ErpEngReworkDO::getMeasurementId, measurementId)
                .set(ErpEngReworkDO::getMeasurementId, null));
    }

}
