package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.controller.admin.finance.vo.payment.ErpFinancePaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpFinancePaymentDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpFinancePaymentMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.common.ErpBizTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseReturnService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.FINANCE_PAYMENT_APPROVE_FAIL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinancePaymentServiceImpl} 的单元测试
 *
 * 覆盖：一步创建并审批付款单的成功路径、审批失败传播、事务注解。
 */
@ExtendWith(MockitoExtension.class)
class ErpFinancePaymentServiceImplTest {

    private static final Long PAYMENT_ID = 900L;
    private static final Long SUPPLIER_ID = 100L;
    private static final Long PURCHASE_IN_ID = 200L;
    private static final Long ACCOUNT_ID = 300L;
    private static final String PAYMENT_NO = "FKD20261118000001";

    @Mock
    private ErpFinancePaymentMapper financePaymentMapper;
    @Mock
    private ErpFinancePaymentItemMapper financePaymentItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseReturnService purchaseReturnService;
    @Mock
    private AdminUserApi adminUserApi;

    @InjectMocks
    private ErpFinancePaymentServiceImpl financePaymentService;

    @Test
    void createAndApproveFinancePayment_success_createsThenApproves() {
        stubCreateDependencies();
        when(financePaymentMapper.selectById(PAYMENT_ID))
                .thenReturn(financePayment(ErpAuditStatus.PROCESS.getStatus()));
        when(financePaymentMapper.updateByIdAndStatus(eq(PAYMENT_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any(ErpFinancePaymentDO.class))).thenReturn(1);

        Long id = financePaymentService.createAndApproveFinancePayment(paymentReq());

        assertThat(id).isEqualTo(PAYMENT_ID);
        // 先创建（插入 -> 回写采购付款金额），后审批（读取 -> 状态更新）
        InOrder ordered = inOrder(financePaymentMapper, financePaymentItemMapper);
        ordered.verify(financePaymentMapper).selectByNo(PAYMENT_NO);
        ordered.verify(financePaymentMapper).insert(any(ErpFinancePaymentDO.class));
        ordered.verify(financePaymentItemMapper).insertBatch(any());
        ordered.verify(financePaymentMapper).selectById(PAYMENT_ID);
        ordered.verify(financePaymentMapper).updateByIdAndStatus(eq(PAYMENT_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any(ErpFinancePaymentDO.class));
        verify(purchaseInService).updatePurchaseInPaymentPrice(PURCHASE_IN_ID,
                new BigDecimal("1000.00"));
    }

    @Test
    void createAndApproveFinancePayment_approveFail_propagatesWithoutStatusUpdate() {
        stubCreateDependencies();
        // 审批前置校验读取到已审核状态 -> 抛出审核失败，不再执行状态更新
        when(financePaymentMapper.selectById(PAYMENT_ID))
                .thenReturn(financePayment(ErpAuditStatus.APPROVE.getStatus()));

        assertThatThrownBy(() -> financePaymentService.createAndApproveFinancePayment(paymentReq()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FINANCE_PAYMENT_APPROVE_FAIL.getCode());
        verify(financePaymentMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    void createAndApproveFinancePayment_declaresTransactionalWithRollbackForException()
            throws NoSuchMethodException {
        Method method = ErpFinancePaymentServiceImpl.class.getMethod(
                "createAndApproveFinancePayment", ErpFinancePaymentSaveReqVO.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.rollbackFor()).contains(Exception.class);
    }

    // ========== 构造辅助 ==========

    private void stubCreateDependencies() {
        when(purchaseInService.validatePurchaseIn(PURCHASE_IN_ID)).thenReturn(purchaseIn());
        when(noRedisDAO.generate(ErpNoRedisDAO.FINANCE_PAYMENT_NO_PREFIX)).thenReturn(PAYMENT_NO);
        when(financePaymentMapper.selectByNo(PAYMENT_NO)).thenReturn(null);
        doAnswer(invocation -> {
            ErpFinancePaymentDO payment = invocation.getArgument(0);
            payment.setId(PAYMENT_ID);
            return 1;
        }).when(financePaymentMapper).insert(any(ErpFinancePaymentDO.class));
        when(financePaymentItemMapper.selectPaymentPriceSumByBizIdAndBizType(
                PURCHASE_IN_ID, ErpBizTypeEnum.PURCHASE_IN.getType()))
                .thenReturn(new BigDecimal("1000.00"));
    }

    private static ErpFinancePaymentSaveReqVO paymentReq() {
        ErpFinancePaymentSaveReqVO reqVO = new ErpFinancePaymentSaveReqVO();
        reqVO.setPaymentTime(LocalDateTime.of(2026, 11, 18, 10, 0));
        reqVO.setSupplierId(SUPPLIER_ID);
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setDiscountPrice(BigDecimal.ZERO);
        ErpFinancePaymentSaveReqVO.Item item = new ErpFinancePaymentSaveReqVO.Item();
        item.setBizType(ErpBizTypeEnum.PURCHASE_IN.getType());
        item.setBizId(PURCHASE_IN_ID);
        item.setPaidPrice(BigDecimal.ZERO);
        item.setPaymentPrice(new BigDecimal("1000.00"));
        reqVO.setItems(List.of(item));
        return reqVO;
    }

    private static ErpPurchaseInDO purchaseIn() {
        return ErpPurchaseInDO.builder()
                .id(PURCHASE_IN_ID)
                .no("CG20261118000001")
                .supplierId(SUPPLIER_ID)
                .totalPrice(new BigDecimal("1000.00"))
                .build();
    }

    private static ErpFinancePaymentDO financePayment(Integer status) {
        return ErpFinancePaymentDO.builder()
                .id(PAYMENT_ID)
                .no(PAYMENT_NO)
                .supplierId(SUPPLIER_ID)
                .accountId(ACCOUNT_ID)
                .status(status)
                .build();
    }

}
