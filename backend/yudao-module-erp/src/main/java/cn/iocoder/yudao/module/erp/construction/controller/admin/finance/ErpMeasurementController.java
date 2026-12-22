package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementApproveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionCorrectReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementConsumptionSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpMeasurementService;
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

@Tag(name = "管理后台 - erp 月度计量")
@RestController
@RequestMapping("/erp/measurement")
@Validated
public class ErpMeasurementController {

    @Resource
    private ErpMeasurementService measurementService;

    @GetMapping("/page")
    @Operation(summary = "获得月度计量分页")
    @PreAuthorize("@ss.hasPermission('erp:measurement:query')")
    public CommonResult<PageResult<MeasurementRespVO>> getMeasurementPage(
            @Valid MeasurementPageReqVO pageReqVO) {
        return success(measurementService.getMeasurementPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得月度计量（含明细）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:query')")
    public CommonResult<MeasurementRespVO> getMeasurement(@RequestParam("id") Long id) {
        return success(measurementService.getMeasurement(id));
    }

    @GetMapping("/list-items")
    @Operation(summary = "获得月度计量明细列表")
    @Parameter(name = "measurementId", description = "计量单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:query')")
    public CommonResult<List<MeasurementItemRespVO>> getMeasurementItemList(
            @RequestParam("measurementId") Long measurementId) {
        return success(measurementService.getMeasurementItemList(measurementId));
    }

    @PostMapping("/create")
    @Operation(summary = "创建月度计量")
    @PreAuthorize("@ss.hasPermission('erp:measurement:create')")
    public CommonResult<Long> createMeasurement(@Valid @RequestBody MeasurementSaveReqVO createReqVO) {
        return success(measurementService.createMeasurement(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新月度计量（仅草稿）")
    @PreAuthorize("@ss.hasPermission('erp:measurement:update')")
    public CommonResult<Boolean> updateMeasurement(@Valid @RequestBody MeasurementSaveReqVO updateReqVO) {
        measurementService.updateMeasurement(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除月度计量（仅草稿）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:delete')")
    public CommonResult<Boolean> deleteMeasurement(@RequestParam("id") Long id) {
        measurementService.deleteMeasurement(id);
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交月度计量")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:submit')")
    public CommonResult<Boolean> submitMeasurement(@RequestParam("id") Long id) {
        measurementService.submitMeasurement(id);
        return success(true);
    }

    @PostMapping("/approve")
    @Operation(summary = "审定月度计量")
    @PreAuthorize("@ss.hasPermission('erp:measurement:approve')")
    public CommonResult<Boolean> approveMeasurement(@Valid @RequestBody MeasurementApproveReqVO approveReqVO) {
        measurementService.approveMeasurement(approveReqVO);
        return success(true);
    }

    @PutMapping("/update-consumptions")
    @Operation(summary = "修改月度计量材料消耗（仅草稿/已申报）")
    @PreAuthorize("@ss.hasPermission('erp:measurement:update-consumption')")
    public CommonResult<Boolean> updateConsumptions(
            @Valid @RequestBody MeasurementConsumptionSaveReqVO updateReqVO) {
        measurementService.updateConsumptions(updateReqVO);
        return success(true);
    }

    @PostMapping("/correct-consumption")
    @Operation(summary = "更正已审定计量材料消耗（管理员，生成 104 流水）")
    @PreAuthorize("@ss.hasPermission('erp:measurement:update-consumption')")
    public CommonResult<Boolean> correctConsumption(
            @Valid @RequestBody MeasurementConsumptionCorrectReqVO correctReqVO) {
        measurementService.correctConsumption(correctReqVO);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "退回月度计量（仅已申报；已审定须在应收台账退回）")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:approve') or @ss.hasPermission('erp:measurement:void')")
    public CommonResult<Boolean> returnMeasurement(@RequestParam("id") Long id) {
        measurementService.returnDeclaredMeasurement(id);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废月度计量")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:measurement:void')")
    public CommonResult<Boolean> voidMeasurement(@RequestParam("id") Long id) {
        measurementService.voidMeasurement(id);
        return success(true);
    }

}
