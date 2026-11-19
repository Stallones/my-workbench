package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * erp 质保金台账 Mapper
 */
@Mapper
public interface ErpFinRetentionMapper extends BaseMapperX<ErpFinRetentionDO> {

    default PageResult<ErpFinRetentionDO> selectPage(RetentionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinRetentionDO>()
                .eqIfPresent(ErpFinRetentionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinRetentionDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinRetentionDO::getRetentionType, reqVO.getRetentionType())
                .eqIfPresent(ErpFinRetentionDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpFinRetentionDO::getId));
    }

    default ErpFinRetentionDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinRetentionDO::getId, id);
    }

    default ErpFinRetentionDO selectByContractIdAndType(Long contractId, String retentionType) {
        return selectOne(ErpFinRetentionDO::getContractId, contractId,
                ErpFinRetentionDO::getRetentionType, retentionType);
    }

}
