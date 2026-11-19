package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.projectdoc.ProjectDocSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDocDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectDocMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_ERP_DOC_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_ERP_DOC_NOT_EXISTS;

/**
 * erp 项目与 ERP 单据关联 Service 实现类
 */
@Service
@Validated
public class ErpProjectDocServiceImpl implements ErpProjectDocService {

    @Resource
    private ErpProjectDocMapper projectErpDocMapper;
    @Resource
    private ErpProjectService projectService;

    @Override
    public Long createProjectDoc(ProjectDocSaveReqVO createReqVO) {
        // 1. 校验项目存在
        projectService.validateProjectExists(createReqVO.getProjectId());
        // 2. 校验 biz_type + biz_id 唯一，重复插入拒绝
        ErpProjectDocDO exists = projectErpDocMapper.selectByBizTypeAndBizId(
                createReqVO.getBizType(), createReqVO.getBizId());
        if (exists != null) {
            throw exception(PROJECT_ERP_DOC_EXISTS, createReqVO.getBizType(), createReqVO.getBizId());
        }
        // 3. 插入
        ErpProjectDocDO erpDoc = BeanUtils.toBean(createReqVO, ErpProjectDocDO.class);
        projectErpDocMapper.insert(erpDoc);
        return erpDoc.getId();
    }

    @Override
    public void deleteProjectDoc(Long id) {
        // 1. 校验存在
        validateProjectDocExists(id);
        // 2. 删除
        projectErpDocMapper.deleteById(id);
    }

    @Override
    public ErpProjectDocDO validateProjectDocExists(Long id) {
        ErpProjectDocDO erpDoc = projectErpDocMapper.selectById(id);
        if (erpDoc == null) {
            throw exception(PROJECT_ERP_DOC_NOT_EXISTS);
        }
        return erpDoc;
    }

    @Override
    public PageResult<ProjectDocRespVO> getProjectDocPage(ProjectDocPageReqVO pageReqVO) {
        PageResult<ErpProjectDocDO> pageResult = projectErpDocMapper.selectPage(pageReqVO);
        return BeanUtils.toBean(pageResult, ProjectDocRespVO.class);
    }

    @Override
    public List<ProjectDocRespVO> getProjectDocListByProjectId(Long projectId) {
        List<ErpProjectDocDO> list = projectErpDocMapper.selectListByProjectId(projectId);
        return BeanUtils.toBean(list, ProjectDocRespVO.class);
    }

}
