package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateListReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkRateService;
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

@Tag(name = "管理后台 - erp 工价")
@RestController
@RequestMapping("/erp/work-rate")
@Validated
public class ErpWorkRateController {

    @Resource
    private ErpWorkRateService workRateService;

    @PostMapping("/create")
    @Operation(summary = "创建工价")
    @PreAuthorize("@ss.hasPermission('erp:work-rate:create')")
    public CommonResult<Long> createWorkRate(@Valid @RequestBody WorkRateSaveReqVO createReqVO) {
        return success(workRateService.createWorkRate(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新工价")
    @PreAuthorize("@ss.hasPermission('erp:work-rate:update')")
    public CommonResult<Boolean> updateWorkRate(@Valid @RequestBody WorkRateSaveReqVO updateReqVO) {
        workRateService.updateWorkRate(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除工价")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:work-rate:delete')")
    public CommonResult<Boolean> deleteWorkRate(@RequestParam("id") Long id) {
        workRateService.deleteWorkRate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得工价")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:work-rate:query')")
    public CommonResult<WorkRateRespVO> getWorkRate(@RequestParam("id") Long id) {
        return success(workRateService.getWorkRateVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得工价分页")
    @PreAuthorize("@ss.hasPermission('erp:work-rate:query')")
    public CommonResult<PageResult<WorkRateRespVO>> getWorkRatePage(@Valid WorkRatePageReqVO pageReqVO) {
        return success(workRateService.getWorkRatePage(pageReqVO));
    }

    @GetMapping("/list")
    @Operation(summary = "获得工价列表")
    @PreAuthorize("@ss.hasPermission('erp:work-rate:query')")
    public CommonResult<List<WorkRateRespVO>> getWorkRateList(@Valid WorkRateListReqVO reqVO) {
        return success(workRateService.getWorkRateList(reqVO));
    }

}
