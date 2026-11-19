package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.teammember.TeamMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamMemberDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMemberMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 班组成员 Service 实现类
 */
@Service
@Validated
public class ErpTeamMemberServiceImpl implements ErpTeamMemberService {

    @Resource
    private ErpTeamMemberMapper teamMemberMapper;
    @Resource
    private ErpTeamMapper teamMapper;
    @Resource
    private ErpWorkerMapper workerMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTeamMember(TeamMemberSaveReqVO createReqVO) {
        // 1. 校验班组、工人存在，且未重复加入
        validateTeamExists(createReqVO.getTeamId());
        validateWorkerExists(createReqVO.getWorkerId());
        validateTeamMemberUnique(null, createReqVO.getTeamId(), createReqVO.getWorkerId());
        // 2. 插入
        ErpTeamMemberDO member = BeanUtils.toBean(createReqVO, ErpTeamMemberDO.class);
        if (member.getIsLeader() == null) {
            member.setIsLeader(false);
        }
        teamMemberMapper.insert(member);
        // 3. 是班组长时同步班组
        if (Boolean.TRUE.equals(member.getIsLeader())) {
            teamMapper.updateLeaderWorkerId(member.getTeamId(), member.getWorkerId());
        }
        return member.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTeamMember(TeamMemberSaveReqVO updateReqVO) {
        // 1. 校验成员存在、班组、工人存在、未重复加入
        ErpTeamMemberDO oldMember = validateTeamMemberExists(updateReqVO.getId());
        validateTeamExists(updateReqVO.getTeamId());
        validateWorkerExists(updateReqVO.getWorkerId());
        validateTeamMemberUnique(updateReqVO.getId(), updateReqVO.getTeamId(), updateReqVO.getWorkerId());
        // 2. 更新
        teamMemberMapper.updateById(BeanUtils.toBean(updateReqVO, ErpTeamMemberDO.class));
        // 3. 同步班组长的 leaderWorkerId
        boolean wasLeader = Boolean.TRUE.equals(oldMember.getIsLeader());
        boolean effectiveLeader = updateReqVO.getIsLeader() != null
                ? updateReqVO.getIsLeader() : wasLeader;
        boolean relationChanged = !Objects.equals(oldMember.getTeamId(), updateReqVO.getTeamId())
                || !Objects.equals(oldMember.getWorkerId(), updateReqVO.getWorkerId());
        if (wasLeader && (relationChanged || Boolean.FALSE.equals(updateReqVO.getIsLeader()))) {
            clearTeamLeaderIfMatches(oldMember.getTeamId(), oldMember.getWorkerId());
        }
        if (effectiveLeader) {
            teamMapper.updateLeaderWorkerId(updateReqVO.getTeamId(), updateReqVO.getWorkerId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTeamMember(Long id) {
        // 1. 校验存在
        ErpTeamMemberDO member = validateTeamMemberExists(id);
        // 2. 删除
        teamMemberMapper.deleteById(id);
        // 3. 删除的是班组长时清空班组
        if (Boolean.TRUE.equals(member.getIsLeader())) {
            clearTeamLeaderIfMatches(member.getTeamId(), member.getWorkerId());
        }
    }

    @Override
    public ErpTeamMemberDO validateTeamMemberExists(Long id) {
        ErpTeamMemberDO member = teamMemberMapper.selectById(id);
        if (member == null) {
            throw exception(TEAM_MEMBER_NOT_EXISTS);
        }
        return member;
    }

    @Override
    public List<ErpTeamMemberDO> getTeamMemberList(Long teamId) {
        return teamMemberMapper.selectListByTeamId(teamId);
    }

    private void validateTeamExists(Long teamId) {
        if (teamMapper.selectById(teamId) == null) {
            throw exception(TEAM_NOT_EXISTS);
        }
    }

    private void validateWorkerExists(Long workerId) {
        if (workerMapper.selectById(workerId) == null) {
            throw exception(WORKER_NOT_EXISTS);
        }
    }

    private void validateTeamMemberUnique(Long id, Long teamId, Long workerId) {
        ErpTeamMemberDO member = teamMemberMapper.selectByTeamIdAndWorkerId(teamId, workerId);
        if (member != null && !member.getId().equals(id)) {
            throw exception(TEAM_MEMBER_EXISTS, teamId, workerId);
        }
    }

    private void clearTeamLeaderIfMatches(Long teamId, Long workerId) {
        ErpTeamDO team = teamMapper.selectById(teamId);
        if (team != null && Objects.equals(team.getLeaderWorkerId(), workerId)) {
            teamMapper.updateLeaderWorkerId(teamId, null);
        }
    }

}
