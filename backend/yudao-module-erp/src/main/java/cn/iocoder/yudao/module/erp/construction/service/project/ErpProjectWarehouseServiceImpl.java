package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 项目现场仓 Service 实现类
 */
@Service
@Validated
public class ErpProjectWarehouseServiceImpl implements ErpProjectWarehouseService {

    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpMasterDataAdapter erpAdapter;

    @Override
    public Long createProjectWarehouse(ProjectWarehouseSaveReqVO createReqVO) {
        // 1. 校验项目存在
        projectService.validateProjectExists(createReqVO.getProjectId());
        // 2. 校验 ERP 仓库存在
        if (erpAdapter.getWarehouse(createReqVO.getWarehouseId()) == null) {
            throw exception(PROJECT_WAREHOUSE_ERP_WAREHOUSE_NOT_EXISTS, createReqVO.getWarehouseId());
        }
        // 3. 校验 project_id + warehouse_id 唯一
        ErpProjectWarehouseDO exists = projectWarehouseMapper.selectByProjectIdAndWarehouseId(
                createReqVO.getProjectId(), createReqVO.getWarehouseId());
        if (exists != null) {
            throw exception(PROJECT_WAREHOUSE_EXISTS, createReqVO.getProjectId(), createReqVO.getWarehouseId());
        }
        // 3.1 校验该仓库未被其他项目绑定（对齐唯一索引 uk_erp_project_warehouse_warehouse）
        ErpProjectWarehouseDO boundOther = projectWarehouseMapper.selectByWarehouseId(createReqVO.getWarehouseId());
        if (boundOther != null) {
            throw exception(PROJECT_WAREHOUSE_BOUND_OTHER_PROJECT,
                    createReqVO.getWarehouseId(), boundOther.getProjectId());
        }
        // 4. 校验同一项目只能有一个默认仓
        boolean isDefault = Boolean.TRUE.equals(createReqVO.getIsDefault());
        if (isDefault && projectWarehouseMapper.selectDefaultByProjectId(createReqVO.getProjectId()) != null) {
            throw exception(PROJECT_WAREHOUSE_DEFAULT_EXISTS, createReqVO.getProjectId());
        }
        // 5. 插入
        ErpProjectWarehouseDO warehouse = BeanUtils.toBean(createReqVO, ErpProjectWarehouseDO.class);
        warehouse.setIsDefault(isDefault);
        projectWarehouseMapper.insert(warehouse);
        return warehouse.getId();
    }

    @Override
    public void deleteProjectWarehouse(Long id) {
        // 1. 校验存在
        validateProjectWarehouseExists(id);
        // 2. 删除
        projectWarehouseMapper.deleteById(id);
    }

    @Override
    public ErpProjectWarehouseDO validateProjectWarehouseExists(Long id) {
        ErpProjectWarehouseDO warehouse = projectWarehouseMapper.selectById(id);
        if (warehouse == null) {
            throw exception(PROJECT_WAREHOUSE_NOT_EXISTS);
        }
        return warehouse;
    }

    @Override
    public ProjectWarehouseRespVO getProjectWarehouseVO(Long id) {
        ErpProjectWarehouseDO warehouse = validateProjectWarehouseExists(id);
        return buildProjectWarehouseRespVOList(Collections.singletonList(warehouse)).get(0);
    }

    @Override
    public PageResult<ProjectWarehouseRespVO> getProjectWarehousePage(ProjectWarehousePageReqVO pageReqVO) {
        PageResult<ErpProjectWarehouseDO> pageResult = projectWarehouseMapper.selectPage(pageReqVO);
        List<ProjectWarehouseRespVO> voList = buildProjectWarehouseRespVOList(pageResult.getList());
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    public List<ProjectWarehouseRespVO> getProjectWarehouseListByProjectId(Long projectId) {
        List<ErpProjectWarehouseDO> list = projectWarehouseMapper.selectListByProjectId(projectId);
        return buildProjectWarehouseRespVOList(list);
    }

    /**
     * 将项目现场仓 DO 列表转换为 VO，并填充 ERP 仓库名称
     *
     * @param list 项目现场仓列表
     * @return 项目现场仓 VO 列表
     */
    private List<ProjectWarehouseRespVO> buildProjectWarehouseRespVOList(List<ErpProjectWarehouseDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        return BeanUtils.toBean(list, ProjectWarehouseRespVO.class, vo -> {
            ErpWarehouseDO warehouse = erpAdapter.getWarehouse(vo.getWarehouseId());
            if (warehouse != null) {
                vo.setWarehouseName(warehouse.getName());
            }
        });
    }

}
