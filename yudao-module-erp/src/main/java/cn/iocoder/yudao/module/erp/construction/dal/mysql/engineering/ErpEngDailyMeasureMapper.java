package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.enums.EngDailyMeasureStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 每日计量单 Mapper
 */
@Mapper
public interface ErpEngDailyMeasureMapper extends BaseMapperX<ErpEngDailyMeasureDO> {

    default PageResult<ErpEngDailyMeasureDO> selectPage(EngDailyMeasurePageReqVO reqVO) {
        LambdaQueryWrapperX<ErpEngDailyMeasureDO> wrapper = new LambdaQueryWrapperX<ErpEngDailyMeasureDO>()
                .likeIfPresent(ErpEngDailyMeasureDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpEngDailyMeasureDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpEngDailyMeasureDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpEngDailyMeasureDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpEngDailyMeasureDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpEngDailyMeasureDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpEngDailyMeasureDO::getMeasureDate, reqVO.getMeasureDate());
        if (Boolean.TRUE.equals(reqVO.getMeasured())) {
            wrapper.isNotNull(ErpEngDailyMeasureDO::getMeasurementId);
        } else if (Boolean.FALSE.equals(reqVO.getMeasured())) {
            wrapper.isNull(ErpEngDailyMeasureDO::getMeasurementId);
        }
        return selectPage(reqVO, wrapper.orderByDesc(ErpEngDailyMeasureDO::getMeasureDate)
                .orderByDesc(ErpEngDailyMeasureDO::getId));
    }

    default ErpEngDailyMeasureDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpEngDailyMeasureDO::getId, id);
    }

    default List<ErpEngDailyMeasureDO> selectUnmeasuredList(Long contractId, Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpEngDailyMeasureDO>()
                .eqIfPresent(ErpEngDailyMeasureDO::getContractId, contractId)
                .eqIfPresent(ErpEngDailyMeasureDO::getProjectId, projectId)
                .eq(ErpEngDailyMeasureDO::getStatus, EngDailyMeasureStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngDailyMeasureDO::getMeasurementId)
                .orderByDesc(ErpEngDailyMeasureDO::getMeasureDate)
                .orderByDesc(ErpEngDailyMeasureDO::getId));
    }

    default int claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        return update(null, new LambdaUpdateWrapper<ErpEngDailyMeasureDO>()
                .eq(ErpEngDailyMeasureDO::getId, id)
                .eq(ErpEngDailyMeasureDO::getStatus, EngDailyMeasureStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngDailyMeasureDO::getMeasurementId)
                .eq(ErpEngDailyMeasureDO::getContractId, contractId)
                .eq(ErpEngDailyMeasureDO::getProjectId, projectId)
                .set(ErpEngDailyMeasureDO::getMeasurementId, measurementId));
    }

    default int releaseForMeasurement(Long measurementId) {
        return update(null, new LambdaUpdateWrapper<ErpEngDailyMeasureDO>()
                .eq(ErpEngDailyMeasureDO::getMeasurementId, measurementId)
                .set(ErpEngDailyMeasureDO::getMeasurementId, null));
    }

}
