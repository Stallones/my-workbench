package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionAdjustmentDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 质保金调整 Mapper
 */
@Mapper
public interface ErpFinRetentionAdjustmentMapper extends BaseMapperX<ErpFinRetentionAdjustmentDO> {

    default PageResult<ErpFinRetentionAdjustmentDO> selectPage(RetentionAdjustmentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinRetentionAdjustmentDO>()
                .eqIfPresent(ErpFinRetentionAdjustmentDO::getRetentionId, reqVO.getRetentionId())
                .eqIfPresent(ErpFinRetentionAdjustmentDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinRetentionAdjustmentDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinRetentionAdjustmentDO::getAdjustmentType, reqVO.getAdjustmentType())
                .eqIfPresent(ErpFinRetentionAdjustmentDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpFinRetentionAdjustmentDO::getAdjustmentDate)
                .orderByDesc(ErpFinRetentionAdjustmentDO::getId));
    }

    default ErpFinRetentionAdjustmentDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinRetentionAdjustmentDO::getId, id);
    }

    default List<ErpFinRetentionAdjustmentDO> selectListByRetentionId(Long retentionId) {
        return selectList(new LambdaQueryWrapperX<ErpFinRetentionAdjustmentDO>()
                .eq(ErpFinRetentionAdjustmentDO::getRetentionId, retentionId)
                .orderByDesc(ErpFinRetentionAdjustmentDO::getId));
    }

    /**
     * 统计指定台账下某类型、某状态的调整单数量（逻辑删除由 MyBatis-Plus 自动过滤）
     */
    default Long selectCountByRetentionIdAndTypeAndStatus(Long retentionId, String adjustmentType, Integer status) {
        return selectCount(new LambdaQueryWrapper<ErpFinRetentionAdjustmentDO>()
                .eq(ErpFinRetentionAdjustmentDO::getRetentionId, retentionId)
                .eq(ErpFinRetentionAdjustmentDO::getAdjustmentType, adjustmentType)
                .eq(ErpFinRetentionAdjustmentDO::getStatus, status));
    }

}
