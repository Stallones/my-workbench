package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 项目 Service 实现类
 */
@Service
@Validated
public class ErpProjectServiceImpl implements ErpProjectService {

    @Resource
    private ErpProjectMapper projectMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpWorkLogMapper workLogMapper;
    @Resource
    private ErpMasterDataAdapter erpAdapter;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    public Long createProject(ProjectSaveReqVO createReqVO) {
        // 1. 校验项目状态、业主
        validateProjectStatus(createReqVO.getStatus());
        if (createReqVO.getCustomerId() != null) {
            erpAdapter.validateCustomer(createReqVO.getCustomerId());
        }
        // 2. 插入：编号由后端生成，忽略请求传入值
        ErpProjectDO project = BeanUtils.toBean(createReqVO, ErpProjectDO.class);
        project.setNo(noRedisDAO.generate(ErpNoRedisDAO.PROJECT_NO_PREFIX));
        projectMapper.insert(project);
        return project.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProject(ProjectSaveReqVO updateReqVO) {
        // 1. 校验存在、状态、业主
        ErpProjectDO oldProject = validateProjectExists(updateReqVO.getId());
        validateProjectStatus(updateReqVO.getStatus());
        if (updateReqVO.getCustomerId() != null) {
            erpAdapter.validateCustomer(updateReqVO.getCustomerId());
        }
        // 2. 更新：编号不允许修改，置空后 updateById 会保留数据库原值
        ErpProjectDO updateObj = BeanUtils.toBean(updateReqVO, ErpProjectDO.class);
        updateObj.setNo(null);
        projectMapper.updateById(updateObj);
        // 3. 状态变更时记录单据事件
        if (updateReqVO.getStatus() != null && !Objects.equals(oldProject.getStatus(), updateReqVO.getStatus())) {
            documentEventService.record(DocumentBizTypeConstants.PROJECT, updateReqVO.getId(),
                    "STATUS_CHANGE", oldProject.getStatus(), updateReqVO.getStatus(),
                    null, null, null);
        }
    }

    @Override
    public void deleteProject(Long id) {
        // 1. 校验存在
        validateProjectExists(id);
        // 2. 存在合同时拒绝删除
        if (contractMapper.selectCountByProjectId(id) > 0) {
            throw exception(PROJECT_DELETE_FAIL_CONTRACT_EXISTS, id);
        }
        // 2.1 存在记工单时拒绝删除
        if (workLogMapper.selectCountByProjectId(id) > 0) {
            throw exception(PROJECT_DELETE_FAIL_WORK_LOG_EXISTS, id);
        }
        // 3. 删除
        if (projectMapper.deleteById(id) == 0) {
            throw exception(PROJECT_DELETE_FAIL, id);
        }
    }

    @Override
    public ErpProjectDO validateProjectExists(Long id) {
        ErpProjectDO project = projectMapper.selectById(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    @Override
    public ProjectRespVO getProjectVO(Long id) {
        ErpProjectDO project = validateProjectExists(id);
        return buildProjectRespVOList(Collections.singletonList(project)).get(0);
    }

    @Override
    public List<ErpProjectDO> getProjectList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return projectMapper.selectByIds(ids);
    }

    @Override
    public List<ErpProjectDO> getProjectSimpleList() {
        return projectMapper.selectSimpleList();
    }

    @Override
    public PageResult<ProjectRespVO> getProjectPage(ProjectPageReqVO pageReqVO) {
        PageResult<ErpProjectDO> pageResult = projectMapper.selectPage(pageReqVO);
        List<ProjectRespVO> voList = buildProjectRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    /**
     * 将项目 DO 列表转换为 VO，并批量填工业主名称、项目经理昵称
     *
     * @param list 项目列表
     * @return 项目 VO 列表
     */
    private List<ProjectRespVO> buildProjectRespVOList(List<ErpProjectDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量加载业主
        Set<Long> customerIds = convertSet(list, ErpProjectDO::getCustomerId);
        Map<Long, ErpCustomerDO> customerMap = CollUtil.isEmpty(customerIds)
                ? Collections.emptyMap() : erpAdapter.getCustomerMap(customerIds);
        // 2. 批量加载项目经理
        Map<Long, AdminUserDO> userMap = convertMap(
                adminUserService.getUserList(convertSet(list, ErpProjectDO::getManagerUserId)),
                AdminUserDO::getId);
        // 3. 转换并填充
        return BeanUtils.toBean(list, ProjectRespVO.class, vo -> {
            ErpCustomerDO customer = customerMap.get(vo.getCustomerId());
            if (customer != null) {
                vo.setCustomerName(customer.getName());
            }
            AdminUserDO user = userMap.get(vo.getManagerUserId());
            if (user != null) {
                vo.setManagerUserName(user.getNickname());
            }
        });
    }

    private void validateProjectStatus(Integer status) {
        if (status != null && !ProjectStatusEnum.isValid(status)) {
            throw exception(PROJECT_STATUS_INVALID, status);
        }
    }

}
