package cn.iocoder.yudao.module.erp.construction.controller.admin.labor;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordBatchConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordBatchConfirmRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordMonthStatusRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Tag(name = "管理后台 - erp 餐费统计")
@RestController
@RequestMapping("/erp/construction/meal-record")
@Validated
public class ErpMealRecordController {

    @Resource
    private ErpMealRecordService mealRecordService;

    @GetMapping("/candidates")
    @Operation(summary = "查询餐费勾选候选工人（含当日签到标记）")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<List<MealRecordCandidateRespVO>> getCandidates(
            @RequestParam("projectId") Long projectId,
            @RequestParam("mealDate") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY) LocalDate mealDate) {
        return success(mealRecordService.getCandidates(projectId, mealDate));
    }

    @GetMapping("/default-unit-price")
    @Operation(summary = "获取项目默认餐标单价")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<BigDecimal> getDefaultUnitPrice(
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "mealType", required = false) String mealType) {
        return success(mealRecordService.getDefaultUnitPrice(projectId, mealType));
    }

    @GetMapping("/get-by-date")
    @Operation(summary = "按项目、日期与餐次获得餐费记录")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<MealRecordRespVO> getMealRecordByDate(
            @RequestParam("projectId") Long projectId,
            @RequestParam("mealDate") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY) LocalDate mealDate,
            @RequestParam("mealType") String mealType) {
        return success(mealRecordService.getMealRecordByDate(projectId, mealDate, mealType));
    }

    @GetMapping("/month-status")
    @Operation(summary = "查询某月每日中餐/晚餐登记状态")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<List<MealRecordMonthStatusRespVO>> getMonthStatus(
            @RequestParam("projectId") Long projectId,
            @RequestParam("monthYm") String monthYm) {
        return success(mealRecordService.getMonthStatus(projectId, monthYm));
    }

    @GetMapping("/get")
    @Operation(summary = "获得餐费记录详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<MealRecordRespVO> getMealRecord(@RequestParam("id") Long id) {
        return success(mealRecordService.getMealRecord(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得餐费记录分页")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<PageResult<MealRecordRespVO>> getMealRecordPage(@Valid MealRecordPageReqVO pageReqVO) {
        return success(mealRecordService.getMealRecordPage(pageReqVO));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得餐费记录汇总")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<MealRecordSummaryRespVO> getMealRecordSummary(@Valid MealRecordPageReqVO reqVO) {
        return success(mealRecordService.getMealRecordSummary(reqVO));
    }

    @PostMapping("/save")
    @Operation(summary = "保存餐费记录草稿")
    @PreAuthorize("@ss.hasAnyPermissions('erp:meal-record:create', 'erp:meal-record:update')")
    public CommonResult<Long> saveMealRecord(@Valid @RequestBody MealRecordSaveReqVO reqVO) {
        return success(mealRecordService.saveMealRecord(reqVO));
    }

    @PostMapping("/save-and-confirm")
    @Operation(summary = "保存并确认餐费记录入应付")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:confirm') and (@ss.hasPermission('erp:meal-record:create') or @ss.hasPermission('erp:meal-record:update'))")
    public CommonResult<Long> saveAndConfirmMealRecord(@Valid @RequestBody MealRecordSaveReqVO reqVO) {
        return success(mealRecordService.saveAndConfirmMealRecord(reqVO));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认餐费记录入应付")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:confirm')")
    public CommonResult<Boolean> confirmMealRecord(@RequestParam("id") Long id) {
        mealRecordService.confirmMealRecord(id);
        return success(true);
    }

    @PostMapping("/confirm-batch")
    @Operation(summary = "批量确认餐费记录并按项目与收款方汇总入应付")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:confirm')")
    public CommonResult<MealRecordBatchConfirmRespVO> confirmMealRecordBatch(
            @Valid @RequestBody MealRecordBatchConfirmReqVO reqVO) {
        return success(mealRecordService.confirmMealRecordBatch(reqVO.getIds(), reqVO.getRemark()));
    }

    @PostMapping("/unconfirm")
    @Operation(summary = "退回历史直进餐费记录（已收口至应付台账）")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:unconfirm')")
    public CommonResult<Boolean> unconfirmMealRecord(@RequestParam("id") Long id) {
        throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
    }

    @GetMapping("/settlement/page")
    @Operation(summary = "获得餐费汇总应付单分页")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<PageResult<MealSettlementRespVO>> getMealSettlementPage(
            @Valid MealSettlementPageReqVO pageReqVO) {
        return success(mealRecordService.getMealSettlementPage(pageReqVO));
    }

    @GetMapping("/settlement/summary")
    @Operation(summary = "获得餐费汇总应付单统计")
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<MealSettlementSummaryRespVO> getMealSettlementSummary(
            @Valid MealSettlementPageReqVO reqVO) {
        return success(mealRecordService.getMealSettlementSummary(reqVO));
    }

    @GetMapping("/settlement/get")
    @Operation(summary = "获得餐费汇总应付单详情")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:query')")
    public CommonResult<MealSettlementRespVO> getMealSettlement(@RequestParam("id") Long id) {
        return success(mealRecordService.getMealSettlement(id));
    }

    @PostMapping("/settlement/return")
    @Operation(summary = "退回餐费汇总应付单（已收口至应付台账）")
    @Parameter(name = "id", description = "汇总单编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:unconfirm')")
    public CommonResult<Boolean> returnMealSettlement(@RequestParam("id") Long id) {
        throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除草稿餐费记录")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:meal-record:delete')")
    public CommonResult<Boolean> deleteMealRecord(@RequestParam("id") Long id) {
        mealRecordService.deleteMealRecord(id);
        return success(true);
    }

}
