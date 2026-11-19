package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 工种")
@RestController
@RequestMapping("/erp/work-type")
@Validated
public class ErpWorkTypeController {

    @Resource
    private ErpWorkTypeService workTypeService;

    @PostMapping("/create")
    @Operation(summary = "创建工种")
    @PreAuthorize("@ss.hasPermission('erp:work-type:create')")
    public CommonResult<Long> createWorkType(@Valid @RequestBody WorkTypeSaveReqVO createReqVO) {
        return success(workTypeService.createWorkType(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新工种")
    @PreAuthorize("@ss.hasPermission('erp:work-type:update')")
    public CommonResult<Boolean> updateWorkType(@Valid @RequestBody WorkTypeSaveReqVO updateReqVO) {
        workTypeService.updateWorkType(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除工种")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:work-type:delete')")
    public CommonResult<Boolean> deleteWorkType(@RequestParam("id") Long id) {
        workTypeService.deleteWorkType(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得工种")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-type:query')")
    public CommonResult<WorkTypeRespVO> getWorkType(@RequestParam("id") Long id) {
        return success(workTypeService.getWorkTypeVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得工种分页")
    @PreAuthorize("@ss.hasPermission('erp:work-type:query')")
    public CommonResult<PageResult<WorkTypeRespVO>> getWorkTypePage(@Valid WorkTypePageReqVO pageReqVO) {
        return success(workTypeService.getWorkTypePage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得工种精简列表", description = "主要用于前端的工种下拉选项")
    @Parameter(name = "status", description = "状态：0 正常，20 停用", example = "0")
    public CommonResult<List<WorkTypeSimpleRespVO>> getWorkTypeSimpleList(
            @RequestParam(value = "status", required = false) Integer status) {
        return success(BeanUtils.toBean(workTypeService.getWorkTypeSimpleList(status),
                WorkTypeSimpleRespVO.class));
    }

}
