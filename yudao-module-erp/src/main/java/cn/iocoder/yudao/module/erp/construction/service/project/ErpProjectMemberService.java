package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.member.ProjectMemberSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectMemberDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 项目成员 Service 接口
 */
public interface ErpProjectMemberService {

    /**
     * 创建项目成员
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createProjectMember(@Valid ProjectMemberSaveReqVO createReqVO);

    /**
     * 删除项目成员
     *
     * @param id 编号
     */
    void deleteProjectMember(Long id);

    /**
     * 校验项目成员存在
     *
     * @param id 编号
     * @return 项目成员
     */
    ErpProjectMemberDO validateProjectMemberExists(Long id);

    /**
     * 获得项目成员
     *
     * @param id 编号
     * @return 项目成员
     */
    ProjectMemberRespVO getProjectMemberVO(Long id);

    /**
     * 获得项目成员分页
     *
     * @param pageReqVO 分页查询
     * @return 项目成员分页
     */
    PageResult<ProjectMemberRespVO> getProjectMemberPage(ProjectMemberPageReqVO pageReqVO);

    /**
     * 获得项目下的成员列表
     *
     * @param projectId 项目编号
     * @return 成员列表
     */
    List<ProjectMemberRespVO> getProjectMemberListByProjectId(Long projectId);

}
