package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSelectableStockRespVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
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

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 每日计量单")
@RestController
@RequestMapping("/erp/eng-daily-measure")
@Validated
public class ErpEngDailyMeasureController {

    @Resource
    private ErpEngDailyMeasureService dailyMeasureService;

    @GetMapping("/selectable-stock-list")
    @Operation(summary = "获得可用甲供库存计价项（按项目+现场仓，不区分合同内外）")
    @PreAuthorize("@ss.hasAnyPermissions('erp:daily-measure:query','erp:daily-measure:create','erp:daily-measure:update')")
    public CommonResult<List<EngDailyMeasureSelectableStockRespVO>> getSelectableOwnerStockList(
            @RequestParam("projectId") Long projectId,
            @RequestParam("warehouseId") Long warehouseId) {
        return success(dailyMeasureService.getSelectableOwnerStockList(projectId, warehouseId));
    }

    @PostMapping("/create")
    @Operation(summary = "创建每日计量单草稿")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:create')")
    public CommonResult<Long> createDailyMeasure(@Valid @RequestBody EngDailyMeasureSaveReqVO createReqVO) {
        return success(dailyMeasureService.createDailyMeasure(createReqVO));
    }

    @PostMapping("/create-and-confirm")
    @Operation(summary = "创建并确认每日计量单（立即扣甲供库存）")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:create') and @ss.hasPermission('erp:daily-measure:confirm')")
    public CommonResult<Long> createAndConfirmDailyMeasure(
            @Valid @RequestBody EngDailyMeasureSaveReqVO createReqVO) {
        return success(dailyMeasureService.createAndConfirmDailyMeasure(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新每日计量单草稿")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:update')")
    public CommonResult<Boolean> updateDailyMeasure(@Valid @RequestBody EngDailyMeasureSaveReqVO updateReqVO) {
        dailyMeasureService.updateDailyMeasure(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除每日计量单草稿")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:delete')")
    public CommonResult<Boolean> deleteDailyMeasure(@RequestParam("id") Long id) {
        dailyMeasureService.deleteDailyMeasure(id);
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认每日计量单（扣减甲供库存）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:confirm')")
    public CommonResult<Boolean> confirmDailyMeasure(@RequestParam("id") Long id) {
        dailyMeasureService.confirmDailyMeasure(id);
        return success(true);
    }

    @PostMapping("/unconfirm")
    @Operation(summary = "反确认每日计量单（红冲回库）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:confirm')")
    public CommonResult<Boolean> unconfirmDailyMeasure(@RequestParam("id") Long id) {
        dailyMeasureService.unconfirmDailyMeasure(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废每日计量单（红冲回库）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:void')")
    public CommonResult<Boolean> voidDailyMeasure(@RequestParam("id") Long id) {
        dailyMeasureService.voidDailyMeasure(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得每日计量单详情")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:query')")
    public CommonResult<EngDailyMeasureRespVO> getDailyMeasure(@RequestParam("id") Long id) {
        return success(dailyMeasureService.getDailyMeasureDetail(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得每日计量单分页")
    @PreAuthorize("@ss.hasPermission('erp:daily-measure:query')")
    public CommonResult<PageResult<EngDailyMeasureRespVO>> getDailyMeasurePage(
            @Valid EngDailyMeasurePageReqVO pageReqVO) {
        return success(dailyMeasureService.getDailyMeasurePage(pageReqVO));
    }

    @GetMapping("/unmeasured-list")
    @Operation(summary = "获得待月度计量每日计量单列表")
    @PreAuthorize("@ss.hasAnyPermissions('erp:daily-measure:query','erp:measurement:query','erp:measurement:create','erp:measurement:update')")
    public CommonResult<List<EngDailyMeasureRespVO>> getUnmeasuredDailyMeasureList(
            @RequestParam(value = "contractId", required = false) Long contractId,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(dailyMeasureService.getUnmeasuredDailyMeasureList(contractId, projectId));
    }

}
