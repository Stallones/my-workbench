package cn.iocoder.yudao.module.erp.service.stock;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehouseRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpWarehouseMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DataIntegrityViolationException;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 仓库 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ErpWarehouseServiceImpl implements ErpWarehouseService {

    @Resource
    private ErpWarehouseMapper warehouseMapper;
    @Resource
    private ErpMasterDataReferenceMapper referenceMapper;
    @Resource
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Resource
    private ErpProjectMapper projectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWarehouse(ErpWarehouseSaveReqVO createReqVO) {
        // 插入
        ErpWarehouseDO warehouse = BeanUtils.toBean(createReqVO, ErpWarehouseDO.class);
        warehouseMapper.insert(warehouse);
        // 可选同步项目现场仓绑定
        if (createReqVO.getProjectId() != null) {
            syncProjectBinding(warehouse.getId(), createReqVO.getProjectId(), createReqVO.getProjectDefault());
        }
        // 返回
        return warehouse.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWarehouse(ErpWarehouseSaveReqVO updateReqVO) {
        // 校验存在
        validateWarehouseExists(updateReqVO.getId());
        // 更新
        ErpWarehouseDO updateObj = BeanUtils.toBean(updateReqVO, ErpWarehouseDO.class);
        warehouseMapper.updateById(updateObj);
        // 同步项目现场仓绑定（清空 projectId 即解除绑定）
        syncProjectBinding(updateReqVO.getId(), updateReqVO.getProjectId(), updateReqVO.getProjectDefault());
    }

    private void syncProjectBinding(Long warehouseId, Long projectId, Boolean projectDefault) {
        ErpProjectWarehouseDO existing = projectWarehouseMapper.selectByWarehouseId(warehouseId);
        if (projectId == null) {
            if (existing != null) {
                projectWarehouseMapper.deleteById(existing.getId());
            }
            return;
        }
        if (projectMapper.selectById(projectId) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        boolean isDefault = Boolean.TRUE.equals(projectDefault);
        if (isDefault) {
            ErpProjectWarehouseDO currentDefault = projectWarehouseMapper.selectDefaultByProjectId(projectId);
            if (currentDefault != null && !Objects.equals(currentDefault.getWarehouseId(), warehouseId)) {
                ErpProjectWarehouseDO clearDefault = new ErpProjectWarehouseDO();
                clearDefault.setId(currentDefault.getId());
                clearDefault.setIsDefault(false);
                projectWarehouseMapper.updateById(clearDefault);
            }
        }
        if (existing != null) {
            ErpProjectWarehouseDO updateBinding = new ErpProjectWarehouseDO();
            updateBinding.setId(existing.getId());
            updateBinding.setProjectId(projectId);
            updateBinding.setIsDefault(isDefault);
            projectWarehouseMapper.updateById(updateBinding);
        } else {
            projectWarehouseMapper.insert(ErpProjectWarehouseDO.builder()
                    .projectId(projectId)
                    .warehouseId(warehouseId)
                    .isDefault(isDefault)
                    .build());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWarehouseDefaultStatus(Long id, Boolean defaultStatus) {
        // 1. 校验存在
        validateWarehouseExists(id);

        // 2.1 如果开启，则需要关闭所有其它的默认
        if (defaultStatus) {
            ErpWarehouseDO warehouse = warehouseMapper.selectByDefaultStatus();
            if (warehouse != null) {
                warehouseMapper.updateById(new ErpWarehouseDO().setId(warehouse.getId()).setDefaultStatus(false));
            }
        }
        // 2.2 更新对应的默认状态
        warehouseMapper.updateById(new ErpWarehouseDO().setId(id).setDefaultStatus(defaultStatus));
    }

    @Override
    public void deleteWarehouse(Long id) {
        // 校验存在
        validateWarehouseExists(id);
        if (referenceMapper.countWarehouseReferences(id) > 0) {
            throw exception(WAREHOUSE_DELETE_HAS_REFERENCE, id);
        }
        try {
            warehouseMapper.deleteById(id);
        } catch (DataIntegrityViolationException ex) {
            throw exception(WAREHOUSE_DELETE_HAS_REFERENCE, id);
        }
    }

    private void validateWarehouseExists(Long id) {
        if (warehouseMapper.selectById(id) == null) {
            throw exception(WAREHOUSE_NOT_EXISTS);
        }
    }

    @Override
    public ErpWarehouseDO getWarehouse(Long id) {
        return warehouseMapper.selectById(id);
    }

    @Override
    public List<ErpWarehouseDO> validWarehouseList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        List<ErpWarehouseDO> list = warehouseMapper.selectByIds(ids);
        Map<Long, ErpWarehouseDO> warehouseMap = convertMap(list, ErpWarehouseDO::getId);
        for (Long id : ids) {
            ErpWarehouseDO warehouse = warehouseMap.get(id);
            if (warehouseMap.get(id) == null) {
                throw exception(WAREHOUSE_NOT_EXISTS);
            }
            if (CommonStatusEnum.isDisable(warehouse.getStatus())) {
                throw exception(WAREHOUSE_NOT_ENABLE, warehouse.getName());
            }
        }
        return list;
    }

    @Override
    public List<ErpWarehouseDO> getWarehouseListByStatus(Integer status) {
        return warehouseMapper.selectListByStatus(status);
    }

    @Override
    public List<ErpWarehouseDO> getWarehouseList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return warehouseMapper.selectByIds(ids);
    }

    @Override
    public PageResult<ErpWarehouseDO> getWarehousePage(ErpWarehousePageReqVO pageReqVO) {
        if (pageReqVO.getProjectId() != null) {
            List<ErpProjectWarehouseDO> bindings = projectWarehouseMapper.selectListByProjectId(pageReqVO.getProjectId());
            if (CollUtil.isEmpty(bindings)) {
                return PageResult.empty();
            }
            Set<Long> warehouseIds = convertSet(bindings, ErpProjectWarehouseDO::getWarehouseId);
            return warehouseMapper.selectPage(pageReqVO, warehouseIds);
        }
        return warehouseMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ErpWarehouseRespVO> enrichWarehouseRespVOList(List<ErpWarehouseRespVO> list) {
        if (CollUtil.isEmpty(list)) {
            return list;
        }
        Set<Long> warehouseIds = convertSet(list, ErpWarehouseRespVO::getId);
        List<ErpProjectWarehouseDO> bindings = projectWarehouseMapper.selectListByWarehouseIds(warehouseIds);
        if (CollUtil.isEmpty(bindings)) {
            list.forEach(vo -> vo.setProjectDefault(false));
            return list;
        }
        Map<Long, ErpProjectWarehouseDO> bindingMap = convertMap(bindings, ErpProjectWarehouseDO::getWarehouseId);
        Set<Long> projectIds = convertSet(bindings, ErpProjectWarehouseDO::getProjectId);
        Map<Long, ErpProjectDO> projectMap = CollUtil.isEmpty(projectIds)
                ? Collections.emptyMap()
                : convertMap(projectMapper.selectByIds(projectIds), ErpProjectDO::getId);
        for (ErpWarehouseRespVO vo : list) {
            ErpProjectWarehouseDO binding = bindingMap.get(vo.getId());
            if (binding != null) {
                vo.setProjectId(binding.getProjectId());
                vo.setProjectDefault(Boolean.TRUE.equals(binding.getIsDefault()));
                ErpProjectDO project = projectMap.get(binding.getProjectId());
                if (project != null) {
                    vo.setProjectName(project.getName());
                }
            } else {
                vo.setProjectDefault(false);
            }
        }
        return list;
    }

}
