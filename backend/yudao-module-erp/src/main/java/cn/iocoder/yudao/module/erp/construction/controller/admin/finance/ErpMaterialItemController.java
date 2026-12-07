package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 材料清单维护入口：只读写 item_type=MATERIAL，与只读的合同清单（WORK）权限隔离。
 */
@Tag(name = "管理后台 - erp 材料清单")
@RestController
@RequestMapping("/erp/material-item")
@Validated
public class ErpMaterialItemController {

    @Resource
    private ErpBoqItemService boqItemService;

    @GetMapping("/page")
    @Operation(summary = "获得材料清单分页")
    @PreAuthorize("@ss.hasPermission('erp:material-item:query')")
    public CommonResult<PageResult<BoqItemRespVO>> getMaterialItemPage(
            @Valid MaterialItemPageReqVO pageReqVO) {
        return success(boqItemService.getMaterialItemPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得材料清单项")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:material-item:query')")
    public CommonResult<BoqItemRespVO> getMaterialItem(@RequestParam("id") Long id) {
        return success(boqItemService.getMaterialItem(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建材料清单项")
    @PreAuthorize("@ss.hasPermission('erp:material-item:create')")
    public CommonResult<Long> createMaterialItem(
            @Valid @RequestBody MaterialItemSaveReqVO createReqVO) {
        return success(boqItemService.createMaterialItem(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新材料清单项")
    @PreAuthorize("@ss.hasPermission('erp:material-item:update')")
    public CommonResult<Boolean> updateMaterialItem(
            @Valid @RequestBody MaterialItemSaveReqVO updateReqVO) {
        boqItemService.updateMaterialItem(updateReqVO);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用/停用材料清单项", description = "采购辅材仅允许该操作")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @Parameter(name = "status", description = "状态：0 启用，20 停用", required = true, example = "20")
    @PreAuthorize("@ss.hasPermission('erp:material-item:update')")
    public CommonResult<Boolean> updateMaterialItemStatus(@RequestParam("id") Long id,
                                                          @RequestParam("status") Integer status) {
        boqItemService.updateMaterialItemStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除材料清单项")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:material-item:delete')")
    public CommonResult<Boolean> deleteMaterialItem(@RequestParam("id") Long id) {
        boqItemService.deleteMaterialItem(id);
        return success(true);
    }

}
