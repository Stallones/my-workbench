package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectMemberDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMemberMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_MEMBER_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_MEMBER_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_MEMBER_USER_NOT_EXISTS;

/**
 * erp 项目成员 Service 实现类
 */
@Service
@Validated
public class ErpProjectMemberServiceImpl implements ErpProjectMemberService {

    @Resource
    private ErpProjectMemberMapper projectMemberMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private AdminUserService adminUserService;

    @Override
    public Long createProjectMember(ProjectMemberSaveReqVO createReqVO) {
        // 1. 校验项目存在
        projectService.validateProjectExists(createReqVO.getProjectId());
        // 2. 校验系统用户存在
        if (adminUserService.getUser(createReqVO.getUserId()) == null) {
            throw exception(PROJECT_MEMBER_USER_NOT_EXISTS, createReqVO.getUserId());
        }
        // 3. 校验成员唯一（project_id + user_id）
        ErpProjectMemberDO exists = projectMemberMapper.selectByProjectIdAndUserId(
                createReqVO.getProjectId(), createReqVO.getUserId());
        if (exists != null) {
            throw exception(PROJECT_MEMBER_EXISTS, createReqVO.getProjectId(), createReqVO.getUserId());
        }
        // 4. 插入
        ErpProjectMemberDO member = BeanUtils.toBean(createReqVO, ErpProjectMemberDO.class);
        projectMemberMapper.insert(member);
        return member.getId();
    }

    @Override
    public void deleteProjectMember(Long id) {
        // 1. 校验存在
        validateProjectMemberExists(id);
        // 2. 删除
        projectMemberMapper.deleteById(id);
    }

    @Override
    public ErpProjectMemberDO validateProjectMemberExists(Long id) {
        ErpProjectMemberDO member = projectMemberMapper.selectById(id);
        if (member == null) {
            throw exception(PROJECT_MEMBER_NOT_EXISTS);
        }
        return member;
    }

    @Override
    public ProjectMemberRespVO getProjectMemberVO(Long id) {
        ErpProjectMemberDO member = validateProjectMemberExists(id);
        return buildProjectMemberRespVOList(Collections.singletonList(member)).get(0);
    }

    @Override
    public PageResult<ProjectMemberRespVO> getProjectMemberPage(ProjectMemberPageReqVO pageReqVO) {
        PageResult<ErpProjectMemberDO> pageResult = projectMemberMapper.selectPage(pageReqVO);
        List<ProjectMemberRespVO> voList = buildProjectMemberRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    public List<ProjectMemberRespVO> getProjectMemberListByProjectId(Long projectId) {
        List<ErpProjectMemberDO> list = projectMemberMapper.selectListByProjectId(projectId);
        return buildProjectMemberRespVOList(list);
    }

    /**
     * 将项目成员 DO 列表转换为 VO，并批量填充用户昵称
     *
     * @param list 项目成员列表
     * @return 项目成员 VO 列表
     */
    private List<ProjectMemberRespVO> buildProjectMemberRespVOList(List<ErpProjectMemberDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserDO> userMap = convertMap(
                adminUserService.getUserList(convertSet(list, ErpProjectMemberDO::getUserId)),
                AdminUserDO::getId);
        return BeanUtils.toBean(list, ProjectMemberRespVO.class, vo -> {
            AdminUserDO user = userMap.get(vo.getUserId());
            if (user != null) {
                vo.setUserName(user.getNickname());
            }
        });
    }

}
