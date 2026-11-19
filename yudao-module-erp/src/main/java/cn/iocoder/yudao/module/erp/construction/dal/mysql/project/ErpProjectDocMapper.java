package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 项目与 ERP 单据关联 Mapper
 */
@Mapper
public interface ErpProjectDocMapper extends BaseMapperX<ErpProjectDocDO> {

    default PageResult<ErpProjectDocDO> selectPage(ProjectDocPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpProjectDocDO>()
                .eq(ErpProjectDocDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpProjectDocDO::getBizType, reqVO.getBizType())
                .eqIfPresent(ErpProjectDocDO::getBizId, reqVO.getBizId())
                .likeIfPresent(ErpProjectDocDO::getBizNo, reqVO.getBizNo())
                .betweenIfPresent(ErpProjectDocDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpProjectDocDO::getId));
    }

    default List<ErpProjectDocDO> selectListByProjectId(Long projectId) {
        return selectList(ErpProjectDocDO::getProjectId, projectId);
    }

    default ErpProjectDocDO selectByBizTypeAndBizId(String bizType, Long bizId) {
        return selectOne(ErpProjectDocDO::getBizType, bizType,
                ErpProjectDocDO::getBizId, bizId);
    }

}
