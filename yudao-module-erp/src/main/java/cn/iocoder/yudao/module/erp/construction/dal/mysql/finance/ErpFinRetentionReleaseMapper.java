package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleasePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionReleaseDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 质保金释放单 Mapper
 */
@Mapper
public interface ErpFinRetentionReleaseMapper extends BaseMapperX<ErpFinRetentionReleaseDO> {

    default PageResult<ErpFinRetentionReleaseDO> selectPage(RetentionReleasePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpFinRetentionReleaseDO>()
                .eqIfPresent(ErpFinRetentionReleaseDO::getRetentionId, reqVO.getRetentionId())
                .eqIfPresent(ErpFinRetentionReleaseDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpFinRetentionReleaseDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpFinRetentionReleaseDO::getStatus, reqVO.getStatus())
                .orderByDesc(ErpFinRetentionReleaseDO::getReleaseDate)
                .orderByDesc(ErpFinRetentionReleaseDO::getId));
    }

    default ErpFinRetentionReleaseDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpFinRetentionReleaseDO::getId, id);
    }

    default List<ErpFinRetentionReleaseDO> selectListByRetentionId(Long retentionId) {
        return selectList(new LambdaQueryWrapperX<ErpFinRetentionReleaseDO>()
                .eq(ErpFinRetentionReleaseDO::getRetentionId, retentionId)
                .orderByDesc(ErpFinRetentionReleaseDO::getId));
    }

}
