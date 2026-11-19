package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.warehouse.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 项目现场仓 Service 接口
 */
public interface ErpProjectWarehouseService {

    /**
     * 创建项目现场仓映射
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createProjectWarehouse(@Valid ProjectWarehouseSaveReqVO createReqVO);

    /**
     * 删除项目现场仓映射
     *
     * @param id 编号
     */
    void deleteProjectWarehouse(Long id);

    /**
     * 校验项目现场仓映射存在
     *
     * @param id 编号
     * @return 项目现场仓映射
     */
    ErpProjectWarehouseDO validateProjectWarehouseExists(Long id);

    /**
     * 获得项目现场仓
     *
     * @param id 编号
     * @return 项目现场仓
     */
    ProjectWarehouseRespVO getProjectWarehouseVO(Long id);

    /**
     * 获得项目现场仓分页
     *
     * @param pageReqVO 分页查询
     * @return 项目现场仓分页
     */
    PageResult<ProjectWarehouseRespVO> getProjectWarehousePage(ProjectWarehousePageReqVO pageReqVO);

    /**
     * 获得项目下的现场仓列表
     *
     * @param projectId 项目编号
     * @return 现场仓列表
     */
    List<ProjectWarehouseRespVO> getProjectWarehouseListByProjectId(Long projectId);

}
