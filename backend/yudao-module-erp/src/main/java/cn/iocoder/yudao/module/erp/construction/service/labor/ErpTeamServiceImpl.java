package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpTeamMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.TeamStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 班组 Service 实现类
 */
@Service
@Validated
public class ErpTeamServiceImpl implements ErpTeamService {

    @Resource
    private ErpTeamMapper teamMapper;
    @Resource
    private ErpWorkTypeMapper workTypeMapper;
    @Resource
    private ErpWorkerMapper workerMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;

    @Override
    public Long createTeam(TeamSaveReqVO createReqVO) {
        // 1. 校验状态、项目、工种、班组长
        validateTeamStatus(createReqVO.getStatus());
        validateTeamReferences(createReqVO.getProjectId(), createReqVO.getWorkTypeId(),
                createReqVO.getLeaderWorkerId());
        // 2. 插入：编号由后端生成，忽略请求传入值
        ErpTeamDO team = BeanUtils.toBean(createReqVO, ErpTeamDO.class);
        team.setNo(noRedisDAO.generate(ErpNoRedisDAO.TEAM_NO_PREFIX));
        if (team.getStatus() == null) {
            team.setStatus(TeamStatusEnum.NORMAL.getStatus());
        }
        teamMapper.insert(team);
        return team.getId();
    }

    @Override
    public void updateTeam(TeamSaveReqVO updateReqVO) {
        // 1. 校验存在、状态、项目、工种、班组长
        validateTeamExists(updateReqVO.getId());
        validateTeamStatus(updateReqVO.getStatus());
        validateTeamReferences(updateReqVO.getProjectId(), updateReqVO.getWorkTypeId(),
                updateReqVO.getLeaderWorkerId());
        // 2. 更新：编号不允许修改，置空后 updateById 会保留数据库原值
        ErpTeamDO updateObj = BeanUtils.toBean(updateReqVO, ErpTeamDO.class);
        updateObj.setNo(null);
        teamMapper.updateById(updateObj);
    }

    @Override
    public void deleteTeam(Long id) {
        // 1. 校验存在
        validateTeamExists(id);
        // 2. 有效业务引用存在时提示改为停用
        if (referenceMapper.countTeamReferences(id) > 0) {
            throw exception(TEAM_DELETE_HAS_REFERENCE, id);
        }
        try {
            teamMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(TEAM_DELETE_HAS_REFERENCE, id);
        }
    }

    @Override
    public ErpTeamDO validateTeamExists(Long id) {
        ErpTeamDO team = teamMapper.selectById(id);
        if (team == null) {
            throw exception(TEAM_NOT_EXISTS);
        }
        return team;
    }

    @Override
    public TeamRespVO getTeamVO(Long id) {
        return buildTeamRespVOList(Collections.singletonList(validateTeamExists(id))).get(0);
    }

    @Override
    public PageResult<TeamRespVO> getTeamPage(TeamPageReqVO pageReqVO) {
        PageResult<ErpTeamDO> pageResult = teamMapper.selectPage(pageReqVO);
        List<TeamRespVO> voList = buildTeamRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    public List<ErpTeamDO> getTeamSimpleList(Long projectId, Long workTypeId, Integer status) {
        return teamMapper.selectSimpleList(projectId, workTypeId, status);
    }

    @Override
    public List<ErpTeamDO> getTeamList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return teamMapper.selectByIds(ids);
    }

    /**
     * 将班组 DO 列表转换为 VO，并批量填充项目、工种、班组长名称
     *
     * @param list 班组列表
     * @return 班组 VO 列表
     */
    private List<TeamRespVO> buildTeamRespVOList(List<ErpTeamDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量加载项目
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpTeamDO::getProjectId)),
                ErpProjectDO::getId);
        // 2. 批量加载工种
        Set<Long> workTypeIds = convertSet(list, ErpTeamDO::getWorkTypeId);
        Map<Long, ErpWorkTypeDO> workTypeMap = CollUtil.isEmpty(workTypeIds)
                ? Collections.emptyMap() : convertMap(workTypeMapper.selectByIds(workTypeIds), ErpWorkTypeDO::getId);
        // 3. 批量加载班组长
        Set<Long> leaderWorkerIds = convertSet(list, ErpTeamDO::getLeaderWorkerId);
        Map<Long, ErpWorkerDO> workerMap = CollUtil.isEmpty(leaderWorkerIds)
                ? Collections.emptyMap() : convertMap(workerMapper.selectByIds(leaderWorkerIds), ErpWorkerDO::getId);
        // 4. 转换并填充
        return BeanUtils.toBean(list, TeamRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
            ErpWorkerDO leader = workerMap.get(vo.getLeaderWorkerId());
            if (leader != null) {
                vo.setLeaderWorkerName(leader.getName());
            }
        });
    }

    private void validateTeamStatus(Integer status) {
        if (status != null && !TeamStatusEnum.isValid(status)) {
            throw exception(TEAM_STATUS_INVALID, status);
        }
    }

    private void validateTeamReferences(Long projectId, Long workTypeId, Long leaderWorkerId) {
        if (projectId != null) {
            projectService.validateProjectExists(projectId);
        }
        if (workTypeId != null && workTypeMapper.selectById(workTypeId) == null) {
            throw exception(WORK_TYPE_NOT_EXISTS);
        }
        if (leaderWorkerId != null && workerMapper.selectById(leaderWorkerId) == null) {
            throw exception(WORKER_NOT_EXISTS);
        }
    }

}
