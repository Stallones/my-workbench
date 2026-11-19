package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.plan.PaymentPlanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinPaymentPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 付款计划")
@RestController
@RequestMapping("/erp/payment-plan")
@Validated
public class ErpFinPaymentPlanController {

    @Resource
    private ErpFinPaymentPlanService paymentPlanService;

    @GetMapping("/page")
    @Operation(summary = "获得付款计划分页")
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:query')")
    public CommonResult<PageResult<PaymentPlanRespVO>> getPaymentPlanPage(
            @Valid PaymentPlanPageReqVO pageReqVO) {
        return success(paymentPlanService.getPaymentPlanPage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得付款计划")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:query')")
    public CommonResult<PaymentPlanRespVO> getPaymentPlan(@RequestParam("id") Long id) {
        return success(paymentPlanService.getPaymentPlan(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建付款计划")
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:create')")
    public CommonResult<Long> createPaymentPlan(@Valid @RequestBody PaymentPlanSaveReqVO createReqVO) {
        return success(paymentPlanService.createPaymentPlan(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新付款计划（仅未执行）")
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:update')")
    public CommonResult<Boolean> updatePaymentPlan(@Valid @RequestBody PaymentPlanSaveReqVO updateReqVO) {
        paymentPlanService.updatePaymentPlan(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除付款计划（仅未执行）")
    @Parameter(name = "id", description = "计划编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:delete')")
    public CommonResult<Boolean> deletePaymentPlan(@RequestParam("id") Long id) {
        paymentPlanService.deletePaymentPlan(id);
        return success(true);
    }

    @PostMapping("/generate-receivable")
    @Operation(summary = "按付款计划生成应收")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment-plan:generate')")
    public CommonResult<Long> generateReceivable(@RequestParam("id") Long id) {
        ErpFinReceivableDO receivable = paymentPlanService.generateReceivable(id);
        return success(receivable.getId());
    }

}
