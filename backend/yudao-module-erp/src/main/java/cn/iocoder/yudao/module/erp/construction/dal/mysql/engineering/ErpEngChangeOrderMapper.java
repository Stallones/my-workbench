package cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 变更签证单 Mapper
 */
@Mapper
public interface ErpEngChangeOrderMapper extends BaseMapperX<ErpEngChangeOrderDO> {

    default PageResult<ErpEngChangeOrderDO> selectPage(EngChangeOrderPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpEngChangeOrderDO> wrapper = new LambdaQueryWrapperX<ErpEngChangeOrderDO>()
                .likeIfPresent(ErpEngChangeOrderDO::getNo, reqVO.getNo())
                .eqIfPresent(ErpEngChangeOrderDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpEngChangeOrderDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpEngChangeOrderDO::getChangeType, reqVO.getChangeType())
                .eqIfPresent(ErpEngChangeOrderDO::getPeriodYm, reqVO.getPeriodYm())
                .eqIfPresent(ErpEngChangeOrderDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpEngChangeOrderDO::getOccurDate, reqVO.getOccurDate());
        if (reqVO.getTitle() != null && !reqVO.getTitle().trim().isEmpty()) {
            String keyword = reqVO.getTitle().trim();
            wrapper.and(w -> w.like(ErpEngChangeOrderDO::getTitle, keyword)
                    .or().like(ErpEngChangeOrderDO::getWorkContent, keyword));
        }
        if (Boolean.TRUE.equals(reqVO.getMeasured())) {
            wrapper.isNotNull(ErpEngChangeOrderDO::getMeasurementId);
        } else if (Boolean.FALSE.equals(reqVO.getMeasured())) {
            wrapper.isNull(ErpEngChangeOrderDO::getMeasurementId);
        }
        return selectPage(reqVO, wrapper.orderByDesc(ErpEngChangeOrderDO::getId));
    }

    default ErpEngChangeOrderDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpEngChangeOrderDO::getId, id);
    }

    /**
     * 待计量池：已确认且未被月度计量单占用
     */
    default List<ErpEngChangeOrderDO> selectUnmeasuredList(Long contractId, Long projectId) {
        return selectList(new LambdaQueryWrapperX<ErpEngChangeOrderDO>()
                .eqIfPresent(ErpEngChangeOrderDO::getContractId, contractId)
                .eqIfPresent(ErpEngChangeOrderDO::getProjectId, projectId)
                .eq(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngChangeOrderDO::getMeasurementId)
                .orderByAsc(ErpEngChangeOrderDO::getOccurDate)
                .orderByAsc(ErpEngChangeOrderDO::getId));
    }

    /**
     * 原子抢占变更签证单：仅草稿以外的已确认单、且合同/项目匹配、未被其他计量单占用时生效
     *
     * @return 影响行数，必须为 1
     */
    default int claimForMeasurement(Long id, Long measurementId, Long contractId, Long projectId) {
        return update(null, new LambdaUpdateWrapper<ErpEngChangeOrderDO>()
                .eq(ErpEngChangeOrderDO::getId, id)
                .eq(ErpEngChangeOrderDO::getStatus, EngChangeStatusEnum.CONFIRMED.getStatus())
                .isNull(ErpEngChangeOrderDO::getMeasurementId)
                .eq(ErpEngChangeOrderDO::getContractId, contractId)
                .eq(ErpEngChangeOrderDO::getProjectId, projectId)
                .set(ErpEngChangeOrderDO::getMeasurementId, measurementId));
    }

    /**
     * 释放某计量单占用的全部变更签证单，回归待计量池
     */
    default int releaseForMeasurement(Long measurementId) {
        return update(null, new LambdaUpdateWrapper<ErpEngChangeOrderDO>()
                .eq(ErpEngChangeOrderDO::getMeasurementId, measurementId)
                .set(ErpEngChangeOrderDO::getMeasurementId, null));
    }

}
