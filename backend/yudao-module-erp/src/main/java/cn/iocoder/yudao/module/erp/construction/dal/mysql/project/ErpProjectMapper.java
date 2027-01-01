package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectTypeEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 项目 Mapper
 */
@Mapper
public interface ErpProjectMapper extends BaseMapperX<ErpProjectDO> {

    default PageResult<ErpProjectDO> selectPage(ProjectPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpProjectDO>()
                .likeIfPresent(ErpProjectDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpProjectDO::getName, reqVO.getName())
                .eqIfPresent(ErpProjectDO::getProjectType, reqVO.getProjectType())
                .eqIfPresent(ErpProjectDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ErpProjectDO::getManagerUserId, reqVO.getManagerUserId())
                .betweenIfPresent(ErpProjectDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpProjectDO::getId));
    }

    default ErpProjectDO selectByNo(String no) {
        return selectOne(ErpProjectDO::getNo, no);
    }

    default ErpProjectDO selectByDefaultStatus() {
        return selectOne(ErpProjectDO::getDefaultStatus, true);
    }

    default ErpProjectDO selectOverheadProject() {
        return selectOne(ErpProjectDO::getProjectType, ProjectTypeEnum.OVERHEAD.getType());
    }

    default List<ErpProjectDO> selectSimpleList() {
        return selectSimpleList(null);
    }

    default List<ErpProjectDO> selectSimpleList(String projectType) {
        return selectList(new LambdaQueryWrapperX<ErpProjectDO>()
                .eqIfPresent(ErpProjectDO::getProjectType, projectType)
                .orderByDesc(ErpProjectDO::getDefaultStatus)
                .orderByDesc(ErpProjectDO::getId));
    }

}
