package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 工人")
@RestController
@RequestMapping("/erp/worker")
@Validated
public class ErpWorkerController {

    @Resource
    private ErpWorkerService workerService;

    @PostMapping("/create")
    @Operation(summary = "创建工人")
    @PreAuthorize("@ss.hasPermission('erp:worker:create')")
    public CommonResult<Long> createWorker(@Valid @RequestBody WorkerSaveReqVO createReqVO) {
        return success(workerService.createWorker(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新工人")
    @PreAuthorize("@ss.hasPermission('erp:worker:update')")
    public CommonResult<Boolean> updateWorker(@Valid @RequestBody WorkerSaveReqVO updateReqVO) {
        workerService.updateWorker(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除工人")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:worker:delete')")
    public CommonResult<Boolean> deleteWorker(@RequestParam("id") Long id) {
        workerService.deleteWorker(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得工人")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:worker:query')")
    public CommonResult<WorkerRespVO> getWorker(@RequestParam("id") Long id) {
        return success(workerService.getWorkerVO(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得工人分页")
    @PreAuthorize("@ss.hasPermission('erp:worker:query')")
    public CommonResult<PageResult<WorkerRespVO>> getWorkerPage(@Valid WorkerPageReqVO pageReqVO) {
        return success(workerService.getWorkerPage(pageReqVO));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得工人精简列表", description = "主要用于前端的工人下拉选项")
    @Parameter(name = "status", description = "状态：0 在职，10 退场，20 停用", example = "0")
    public CommonResult<List<WorkerSimpleRespVO>> getWorkerSimpleList(
            @RequestParam(value = "status", required = false) Integer status) {
        return success(workerService.getWorkerSimpleList(status));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出工人 Excel")
    @PreAuthorize("@ss.hasPermission('erp:worker:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportWorkerExcel(@Valid WorkerPageReqVO pageReqVO,
                                  HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<WorkerRespVO> pageResult = workerService.getWorkerPage(pageReqVO);
        // 导出 Excel（敏感字段按当前用户权限脱敏或明文）
        ExcelUtils.write(response, "工人档案.xls", "数据", WorkerRespVO.class, pageResult.getList());
    }

}
