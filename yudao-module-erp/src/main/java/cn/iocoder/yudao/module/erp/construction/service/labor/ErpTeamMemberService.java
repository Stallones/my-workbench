package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.teammember.TeamMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamMemberDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 班组成员 Service 接口
 */
public interface ErpTeamMemberService {

    /**
     * 创建班组成员
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createTeamMember(@Valid TeamMemberSaveReqVO createReqVO);

    /**
     * 更新班组成员
     *
     * @param updateReqVO 更新信息
     */
    void updateTeamMember(@Valid TeamMemberSaveReqVO updateReqVO);

    /**
     * 删除班组成员
     *
     * @param id 编号
     */
    void deleteTeamMember(Long id);

    /**
     * 校验班组成员存在
     *
     * @param id 编号
     * @return 班组成员
     */
    ErpTeamMemberDO validateTeamMemberExists(Long id);

    /**
     * 获得班组下的成员列表
     *
     * @param teamId 班组编号
     * @return 成员列表
     */
    List<ErpTeamMemberDO> getTeamMemberList(Long teamId);

}
