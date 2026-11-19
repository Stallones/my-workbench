package cn.iocoder.yudao.module.erp.construction.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * erp 班组 Mapper
 */
@Mapper
public interface ErpTeamMapper extends BaseMapperX<ErpTeamDO> {

    default PageResult<ErpTeamDO> selectPage(TeamPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpTeamDO>()
                .likeIfPresent(ErpTeamDO::getNo, reqVO.getNo())
                .likeIfPresent(ErpTeamDO::getName, reqVO.getName())
                .eqIfPresent(ErpTeamDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpTeamDO::getWorkTypeId, reqVO.getWorkTypeId())
                .eqIfPresent(ErpTeamDO::getLeaderWorkerId, reqVO.getLeaderWorkerId())
                .eqIfPresent(ErpTeamDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ErpTeamDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpTeamDO::getId));
    }

    default ErpTeamDO selectByNo(String no) {
        return selectOne(ErpTeamDO::getNo, no);
    }

    default List<ErpTeamDO> selectSimpleList(Long projectId, Long workTypeId, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpTeamDO>()
                .eqIfPresent(ErpTeamDO::getProjectId, projectId)
                .eqIfPresent(ErpTeamDO::getWorkTypeId, workTypeId)
                .eqIfPresent(ErpTeamDO::getStatus, status)
                .orderByDesc(ErpTeamDO::getId));
    }

    /**
     * 更新班组长；leaderWorkerId 为 null 时清空班组长
     *
     * @param teamId         班组编号
     * @param leaderWorkerId 班组长工人编号
     */
    default void updateLeaderWorkerId(Long teamId, Long leaderWorkerId) {
        update(null, new LambdaUpdateWrapper<ErpTeamDO>()
                .eq(ErpTeamDO::getId, teamId)
                .set(ErpTeamDO::getLeaderWorkerId, leaderWorkerId));
    }

}
