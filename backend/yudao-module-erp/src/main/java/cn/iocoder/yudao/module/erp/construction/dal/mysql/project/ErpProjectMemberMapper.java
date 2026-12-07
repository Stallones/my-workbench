package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectMemberDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 项目成员 Mapper
 */
@Mapper
public interface ErpProjectMemberMapper extends BaseMapperX<ErpProjectMemberDO> {

    default PageResult<ErpProjectMemberDO> selectPage(ProjectMemberPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpProjectMemberDO>()
                .eq(ErpProjectMemberDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpProjectMemberDO::getUserId, reqVO.getUserId())
                .eqIfPresent(ErpProjectMemberDO::getRoleType, reqVO.getRoleType())
                .betweenIfPresent(ErpProjectMemberDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpProjectMemberDO::getId));
    }

    default List<ErpProjectMemberDO> selectListByProjectId(Long projectId) {
        return selectList(ErpProjectMemberDO::getProjectId, projectId);
    }

    default ErpProjectMemberDO selectByProjectIdAndUserId(Long projectId, Long userId) {
        return selectOne(ErpProjectMemberDO::getProjectId, projectId,
                ErpProjectMemberDO::getUserId, userId);
    }

}
