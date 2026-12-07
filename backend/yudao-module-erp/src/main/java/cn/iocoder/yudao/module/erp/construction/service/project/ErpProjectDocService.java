package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 项目与 ERP 单据关联 Service 接口
 */
public interface ErpProjectDocService {

    /**
     * 创建项目 ERP 单据关联
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createProjectDoc(@Valid ProjectDocSaveReqVO createReqVO);

    /**
     * 删除项目 ERP 单据关联
     *
     * @param id 编号
     */
    void deleteProjectDoc(Long id);

    /**
     * 校验项目 ERP 单据关联存在
     *
     * @param id 编号
     * @return 项目 ERP 单据关联
     */
    ErpProjectDocDO validateProjectDocExists(Long id);

    /**
     * 获得项目 ERP 单据关联分页
     *
     * @param pageReqVO 分页查询
     * @return 项目 ERP 单据关联分页
     */
    PageResult<ProjectDocRespVO> getProjectDocPage(ProjectDocPageReqVO pageReqVO);

    /**
     * 获得项目下的 ERP 单据关联列表
     *
     * @param projectId 项目编号
     * @return ERP 单据关联列表
     */
    List<ProjectDocRespVO> getProjectDocListByProjectId(Long projectId);

}
