package cn.iocoder.yudao.module.erp.construction.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentFailReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentConfirmReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement.CashSettlementReturnReqVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - erp 付款")
@RestController
@RequestMapping("/erp/payment")
@Validated
public class ErpPaymentController {

    @Resource
    private ErpFinPaymentService paymentService;

    @PostMapping("/create")
    @Operation(summary = "创建付款单")
    @PreAuthorize("@ss.hasPermission('erp:payment:create')")
    public CommonResult<Long> createPayment(@Valid @RequestBody PaymentSaveReqVO createReqVO) {
        return success(paymentService.createPayment(createReqVO));
    }

    @PostMapping("/create-and-post")
    @Operation(summary = "创建并过账付款单（一步）")
    @PreAuthorize("@ss.hasPermission('erp:payment:create') and @ss.hasPermission('erp:payment:post')")
    public CommonResult<Long> createAndPostPayment(@Valid @RequestBody PaymentSaveReqVO createReqVO) {
        return success(paymentService.createAndPostPayment(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新付款单")
    @PreAuthorize("@ss.hasPermission('erp:payment:update')")
    public CommonResult<Boolean> updatePayment(@Valid @RequestBody PaymentSaveReqVO updateReqVO) {
        paymentService.updatePayment(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除付款单")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:payment:delete')")
    public CommonResult<Boolean> deletePayment(@RequestParam("id") Long id) {
        paymentService.deletePayment(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得付款单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment:query')")
    public CommonResult<PaymentRespVO> getPayment(@RequestParam("id") Long id) {
        return success(paymentService.getPayment(id));
    }

    @GetMapping("/page")
    @Operation(summary = "获得付款单分页")
    @PreAuthorize("@ss.hasPermission('erp:payment:query')")
    public CommonResult<PageResult<PaymentRespVO>> getPaymentPage(@Valid PaymentPageReqVO pageReqVO) {
        return success(paymentService.getPaymentPage(pageReqVO));
    }

    @PostMapping("/approve")
    @Operation(summary = "审批付款单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment:approve')")
    public CommonResult<Boolean> approvePayment(@RequestParam("id") Long id) {
        paymentService.approvePayment(id);
        return success(true);
    }

    @PostMapping("/post")
    @Operation(summary = "付款过账/失败重发")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment:post')")
    public CommonResult<Boolean> postPayment(@RequestParam("id") Long id) {
        paymentService.postPayment(id);
        return success(true);
    }

    @PostMapping("/fail-item")
    @Operation(summary = "标记付款明细失败并回滚源单")
    @PreAuthorize("@ss.hasPermission('erp:payment:post')")
    public CommonResult<Boolean> failPaymentItem(@Valid @RequestBody PaymentFailReqVO failReqVO) {
        paymentService.markPaymentItemFailed(failReqVO);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废付款单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:payment:void')")
    public CommonResult<Boolean> voidPayment(@RequestParam("id") Long id) {
        paymentService.voidPayment(id);
        return success(true);
    }

    @PostMapping("/confirm-post")
    @Operation(summary = "出纳确认并过账付款单")
    @PreAuthorize("@ss.hasPermission('erp:payment:post')")
    public CommonResult<Boolean> confirmPostPayment(
            @Valid @RequestBody PaymentConfirmReqVO confirmReqVO) {
        paymentService.confirmPostPayment(confirmReqVO);
        return success(true);
    }

    @PostMapping("/return")
    @Operation(summary = "出纳退回付款单")
    @PreAuthorize("@ss.hasPermission('erp:payment:post') or @ss.hasPermission('erp:payment:void')")
    public CommonResult<Boolean> returnPayment(
            @Valid @RequestBody CashSettlementReturnReqVO returnReqVO) {
        paymentService.returnPayment(returnReqVO);
        return success(true);
    }

}
