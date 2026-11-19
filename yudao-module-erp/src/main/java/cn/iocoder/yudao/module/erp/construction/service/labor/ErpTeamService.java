package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp 班组 Service 接口
 */
public interface ErpTeamService {

    /**
     * 创建班组
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createTeam(@Valid TeamSaveReqVO createReqVO);

    /**
     * 更新班组
     *
     * @param updateReqVO 更新信息
     */
    void updateTeam(@Valid TeamSaveReqVO updateReqVO);

    /**
     * 删除班组
     *
     * @param id 编号
     */
    void deleteTeam(Long id);

    /**
     * 校验班组存在
     *
     * @param id 编号
     * @return 班组
     */
    ErpTeamDO validateTeamExists(Long id);

    /**
     * 获得班组
     *
     * @param id 编号
     * @return 班组
     */
    TeamRespVO getTeamVO(Long id);

    /**
     * 获得班组分页
     *
     * @param pageReqVO 分页查询
     * @return 班组分页
     */
    PageResult<TeamRespVO> getTeamPage(TeamPageReqVO pageReqVO);

    /**
     * 获得班组精简列表
     *
     * @param projectId  项目编号，可为空
     * @param workTypeId 工种编号，可为空
     * @param status     状态，可为空
     * @return 班组列表
     */
    List<ErpTeamDO> getTeamSimpleList(Long projectId, Long workTypeId, Integer status);

    /**
     * 获得班组列表
     *
     * @param ids 编号数组
     * @return 班组列表
     */
    List<ErpTeamDO> getTeamList(Collection<Long> ids);

}
