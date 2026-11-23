package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockAuxConsumeItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockAuxConsumeService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - 乙供辅材核销")
@RestController
@RequestMapping("/erp/stock-aux-consume")
@Validated
public class ErpStockAuxConsumeController {

    @Resource
    private ErpStockAuxConsumeService auxConsumeService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWarehouseService warehouseService;

    @GetMapping("/page")
    @Operation(summary = "获得辅材核销分页")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<PageResult<ErpStockAuxConsumeRespVO>> getAuxConsumePage(
            @Valid ErpStockAuxConsumePageReqVO pageReqVO) {
        PageResult<ErpStockAuxConsumeDO> pageResult = auxConsumeService.getAuxConsumePage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        Map<Long, List<ErpStockAuxConsumeItemDO>> itemMap = convertMultiMap(
                auxConsumeService.getAuxConsumeItemList(convertSet(pageResult.getList(),
                        ErpStockAuxConsumeDO::getId)), ErpStockAuxConsumeItemDO::getConsumeId);
        Map<Long, ErpProjectDO> projectMap = cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap(
                projectService.getProjectList(convertSet(pageResult.getList(), ErpStockAuxConsumeDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpWarehouseDO> warehouseMap = warehouseService.getWarehouseMap(
                convertSet(pageResult.getList(), ErpStockAuxConsumeDO::getWarehouseId));
        return success(BeanUtils.toBean(pageResult, ErpStockAuxConsumeRespVO.class, vo -> {
            vo.setItems(BeanUtils.toBean(itemMap.get(vo.getId()), ErpStockAuxConsumeRespVO.Item.class));
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpWarehouseDO warehouse = warehouseMap.get(vo.getWarehouseId());
            if (warehouse != null) {
                vo.setWarehouseName(warehouse.getName());
            }
        }));
    }

    @GetMapping("/get")
    @Operation(summary = "获得辅材核销单及明细")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:stock:query')")
    public CommonResult<ErpStockAuxConsumeRespVO> getAuxConsume(@RequestParam("id") Long id) {
        ErpStockAuxConsumeDO consume = auxConsumeService.getAuxConsume(id);
        if (consume == null) {
            return success(null);
        }
        ErpStockAuxConsumeRespVO respVO = BeanUtils.toBean(consume, ErpStockAuxConsumeRespVO.class);
        respVO.setItems(BeanUtils.toBean(auxConsumeService.getAuxConsumeItemList(id),
                ErpStockAuxConsumeRespVO.Item.class));
        if (consume.getProjectId() != null) {
            List<ErpProjectDO> projects = projectService.getProjectList(
                    Collections.singleton(consume.getProjectId()));
            if (CollUtil.isNotEmpty(projects)) {
                respVO.setProjectName(projects.get(0).getName());
            }
        }
        if (consume.getWarehouseId() != null) {
            ErpWarehouseDO warehouse = warehouseService.getWarehouse(consume.getWarehouseId());
            if (warehouse != null) {
                respVO.setWarehouseName(warehouse.getName());
            }
        }
        return success(respVO);
    }

    @PostMapping("/create")
    @Operation(summary = "创建辅材核销（仅 B 料，只扣数量账）")
    @PreAuthorize("@ss.hasPermission('erp:stock:aux-consume')")
    public CommonResult<Long> createAuxConsume(
            @Valid @RequestBody ErpStockAuxConsumeSaveReqVO createReqVO) {
        return success(auxConsumeService.createAuxConsume(createReqVO));
    }

    @PostMapping("/void")
    @Operation(summary = "作废辅材核销单（精确回补原批次）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:stock:aux-consume-void')")
    public CommonResult<Boolean> voidAuxConsume(@RequestParam("id") Long id) {
        auxConsumeService.voidAuxConsume(id);
        return success(true);
    }

}
