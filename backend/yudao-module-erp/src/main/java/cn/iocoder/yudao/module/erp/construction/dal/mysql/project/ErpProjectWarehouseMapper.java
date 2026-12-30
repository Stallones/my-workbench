package cn.iocoder.yudao.module.erp.construction.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import org.apache.ibatis.annotations.Mapper;

import cn.hutool.core.collection.CollUtil;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp 项目现场仓 Mapper
 */
@Mapper
public interface ErpProjectWarehouseMapper extends BaseMapperX<ErpProjectWarehouseDO> {

    default PageResult<ErpProjectWarehouseDO> selectPage(ProjectWarehousePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpProjectWarehouseDO>()
                .eq(ErpProjectWarehouseDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpProjectWarehouseDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(ErpProjectWarehouseDO::getIsDefault, reqVO.getIsDefault())
                .betweenIfPresent(ErpProjectWarehouseDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ErpProjectWarehouseDO::getId));
    }

    default List<ErpProjectWarehouseDO> selectListByProjectId(Long projectId) {
        return selectList(ErpProjectWarehouseDO::getProjectId, projectId);
    }

    default List<ErpProjectWarehouseDO> selectListByWarehouseIds(Collection<Long> warehouseIds) {
        if (CollUtil.isEmpty(warehouseIds)) {
            return Collections.emptyList();
        }
        return selectList(ErpProjectWarehouseDO::getWarehouseId, warehouseIds);
    }

    default ErpProjectWarehouseDO selectByProjectIdAndWarehouseId(Long projectId, Long warehouseId) {
        return selectOne(ErpProjectWarehouseDO::getProjectId, projectId,
                ErpProjectWarehouseDO::getWarehouseId, warehouseId);
    }

    default ErpProjectWarehouseDO selectByWarehouseId(Long warehouseId) {
        return selectOne(ErpProjectWarehouseDO::getWarehouseId, warehouseId);
    }

    default ErpProjectWarehouseDO selectDefaultByProjectId(Long projectId) {
        return selectOne(new LambdaQueryWrapperX<ErpProjectWarehouseDO>()
                .eq(ErpProjectWarehouseDO::getProjectId, projectId)
                .eq(ErpProjectWarehouseDO::getIsDefault, true));
    }

}
