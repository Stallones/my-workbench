package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp 项目 Service 接口
 */
public interface ErpProjectService {

    /**
     * 创建项目
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createProject(@Valid ProjectSaveReqVO createReqVO);

    /**
     * 更新项目
     *
     * @param updateReqVO 更新信息
     */
    void updateProject(@Valid ProjectSaveReqVO updateReqVO);

    /**
     * 更新项目是否默认
     *
     * @param id            编号
     * @param defaultStatus 是否默认
     */
    void updateProjectDefaultStatus(Long id, Boolean defaultStatus);

    /**
     * 删除项目
     *
     * 存在合同时不允许删除
     *
     * @param id 编号
     */
    void deleteProject(Long id);

    /**
     * 校验项目存在
     *
     * @param id 编号
     * @return 项目
     */
    ErpProjectDO validateProjectExists(Long id);

    /**
     * 校验项目为可参与工程业务的真实工程项目（排除公司公共费用项目 OVERHEAD）
     *
     * @param id 编号
     * @return 项目
     */
    ErpProjectDO validateConstructionProject(Long id);

    /**
     * 获得唯一的公司公共费用项目（OVERHEAD）
     *
     * @return 公司公共费用项目
     */
    ErpProjectDO getOverheadProject();

    /**
     * 获得项目
     *
     * @param id 编号
     * @return 项目
     */
    ProjectRespVO getProjectVO(Long id);

    /**
     * 获得项目列表
     *
     * @param ids 编号数组
     * @return 项目列表
     */
    List<ErpProjectDO> getProjectList(Collection<Long> ids);

    /**
     * 获得项目精简列表
     *
     * @return 项目精简列表
     */
    List<ErpProjectDO> getProjectSimpleList();

    /**
     * 按项目类型获得项目精简列表
     *
     * @param projectType 项目类型（可选：PROJECT / OVERHEAD）
     * @return 项目精简列表
     */
    List<ErpProjectDO> getProjectSimpleList(String projectType);

    /**
     * 获得项目分页
     *
     * @param pageReqVO 分页查询
     * @return 项目分页
     */
    PageResult<ProjectRespVO> getProjectPage(ProjectPageReqVO pageReqVO);

}
