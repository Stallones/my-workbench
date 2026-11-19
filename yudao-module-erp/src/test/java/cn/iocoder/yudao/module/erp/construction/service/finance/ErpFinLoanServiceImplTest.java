package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanOffsetDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanOffsetMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BorrowerTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanOffsetBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.LOAN_DELETE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.LOAN_OFFSET_EXCEED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.LOAN_PAY_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_FAIL_LOAN_OFFSET_EXISTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinLoanServiceImpl} 的单元测试
 *
 * 覆盖：余额不变式、放款状态、FIFO 冲销/超额拒绝/结清状态、反向冲销与加锁方法调用。
 */
@ExtendWith(MockitoExtension.class)
class ErpFinLoanServiceImplTest {

    static {
        // 纯单元测试没有 MyBatis-Plus 启动流程，需要手动初始化实体的 TableInfo 供 LambdaUpdateWrapper 使用
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinLoanDO.class);
    }

    private static final Long WORKER_ID = 11L;
    private static final Long LOAN_ID = 100L;
    private static final Long PAYROLL_ID = 500L;
    private static final LocalDate LOAN_DATE = LocalDate.of(2026, 11, 1);

    @Mock
    private ErpFinLoanMapper finLoanMapper;
    @Mock
    private ErpFinLoanOffsetMapper finLoanOffsetMapper;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpDocumentEventService documentEventService;

    @InjectMocks
    private ErpFinLoanServiceImpl finLoanService;

    @Test
    void createLoan_balanceInvariant() {
        LoanSaveReqVO reqVO = buildCreateReqVO("1000.00");
        when(noRedisDAO.generate(anyString())).thenReturn("JZ20261101000001");

        finLoanService.createLoan(reqVO);

        ArgumentCaptor<ErpFinLoanDO> captor = ArgumentCaptor.forClass(ErpFinLoanDO.class);
        verify(finLoanMapper).insert(captor.capture());
        ErpFinLoanDO loan = captor.getValue();
        assertThat(loan.getAmount()).isEqualByComparingTo("1000.000000");
        assertThat(loan.getOffsetAmount()).isEqualByComparingTo("0.000000");
        assertThat(loan.getBalanceAmount()).isEqualByComparingTo("1000.000000");
        assertThat(loan.getOffsetAmount().add(loan.getBalanceAmount()))
                .isEqualByComparingTo(loan.getAmount());
        assertThat(loan.getStatus()).isEqualTo(LoanStatusEnum.PENDING.getStatus());
        assertThat(loan.getNo()).isEqualTo("JZ20261101000001");
    }

    @Test
    void payLoan_pendingToPaid_writesEvent() {
        when(finLoanMapper.selectById(LOAN_ID)).thenReturn(loan(LOAN_ID, "1000", "0", "1000",
                LoanStatusEnum.PENDING.getStatus()));
        when(finLoanMapper.update(isNull(), any())).thenReturn(1);

        finLoanService.payLoan(LOAN_ID);

        verify(documentEventService).record(eq(DocumentBizTypeConstants.LOAN), eq(LOAN_ID),
                eq("PAY"), eq(LoanStatusEnum.PENDING.getStatus()), eq(LoanStatusEnum.PAID.getStatus()),
                isNull(), isNull(), isNull());
    }

    @Test
    void payLoan_notPending_throws() {
        when(finLoanMapper.selectById(LOAN_ID)).thenReturn(loan(LOAN_ID, "1000", "0", "1000",
                LoanStatusEnum.PENDING.getStatus()));
        when(finLoanMapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> finLoanService.payLoan(LOAN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", LOAN_PAY_FAIL_STATUS.getCode());
    }

    @Test
    void offsetLoans_fifoAndSettleStatus() {
        ErpFinLoanDO first = loan(1L, "100", "0", "100", LoanStatusEnum.PAID.getStatus());
        first.setLoanDate(LocalDate.of(2026, 1, 1));
        ErpFinLoanDO second = loan(2L, "200", "0", "200", LoanStatusEnum.PAID.getStatus());
        second.setLoanDate(LocalDate.of(2026, 2, 1));
        when(finLoanMapper.selectListOutstandingForUpdate(WORKER_ID)).thenReturn(List.of(first, second));

        finLoanService.offsetLoans(WORKER_ID, LoanOffsetBizTypeEnum.PAYROLL.getBizType(),
                PAYROLL_ID, new BigDecimal("150"), LocalDate.of(2026, 11, 30));

        // FIFO：第一笔 100 结清，第二笔 50 部分冲销
        verify(finLoanMapper).selectListOutstandingForUpdate(WORKER_ID);
        ArgumentCaptor<ErpFinLoanOffsetDO> offsetCaptor =
                ArgumentCaptor.forClass(ErpFinLoanOffsetDO.class);
        verify(finLoanOffsetMapper, times(2)).insert(offsetCaptor.capture());
        assertThat(offsetCaptor.getAllValues().get(0).getLoanId()).isEqualTo(1L);
        assertThat(offsetCaptor.getAllValues().get(0).getAmount()).isEqualByComparingTo("100.000000");
        assertThat(offsetCaptor.getAllValues().get(1).getLoanId()).isEqualTo(2L);
        assertThat(offsetCaptor.getAllValues().get(1).getAmount()).isEqualByComparingTo("50.000000");
        assertThat(offsetCaptor.getAllValues())
                .allSatisfy(offset -> {
                    assertThat(offset.getBizType()).isEqualTo(LoanOffsetBizTypeEnum.PAYROLL.getBizType());
                    assertThat(offset.getBizId()).isEqualTo(PAYROLL_ID);
                    assertThat(offset.getOffsetDate()).isEqualTo(LocalDate.of(2026, 11, 30));
                });
        // 余额不变式与状态
        assertThat(first.getOffsetAmount()).isEqualByComparingTo("100.000000");
        assertThat(first.getBalanceAmount()).isEqualByComparingTo("0.000000");
        assertThat(first.getStatus()).isEqualTo(LoanStatusEnum.SETTLED.getStatus());
        assertThat(second.getOffsetAmount()).isEqualByComparingTo("50.000000");
        assertThat(second.getBalanceAmount()).isEqualByComparingTo("150.000000");
        assertThat(second.getStatus()).isEqualTo(LoanStatusEnum.PARTIAL_OFFSET.getStatus());
        verify(finLoanMapper).updateById(first);
        verify(finLoanMapper).updateById(second);
    }

    @Test
    void offsetLoans_exceedBalance_throws() {
        ErpFinLoanDO loan = loan(1L, "100", "0", "100", LoanStatusEnum.PAID.getStatus());
        when(finLoanMapper.selectListOutstandingForUpdate(WORKER_ID)).thenReturn(List.of(loan));

        assertThatThrownBy(() -> finLoanService.offsetLoans(WORKER_ID,
                LoanOffsetBizTypeEnum.PAYROLL.getBizType(), PAYROLL_ID,
                new BigDecimal("200"), LocalDate.of(2026, 11, 30)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", LOAN_OFFSET_EXCEED.getCode());
        verify(finLoanOffsetMapper, times(0)).insert(any(ErpFinLoanOffsetDO.class));
        verify(finLoanMapper, times(0)).updateById(any(ErpFinLoanDO.class));
    }

    @Test
    void reverseOffset_restoresLoanAndDeletesOffset() {
        ErpFinLoanOffsetDO offset = ErpFinLoanOffsetDO.builder()
                .id(9L)
                .loanId(1L)
                .bizType(LoanOffsetBizTypeEnum.PAYROLL.getBizType())
                .bizId(PAYROLL_ID)
                .amount(new BigDecimal("100"))
                .offsetDate(LocalDate.of(2026, 11, 30))
                .build();
        when(finLoanOffsetMapper.selectListByBiz(LoanOffsetBizTypeEnum.PAYROLL.getBizType(), PAYROLL_ID))
                .thenReturn(List.of(offset));
        ErpFinLoanDO settled = loan(1L, "100", "100", "0", LoanStatusEnum.SETTLED.getStatus());
        when(finLoanMapper.selectByIdForUpdate(1L)).thenReturn(settled);

        finLoanService.reverseOffset(LoanOffsetBizTypeEnum.PAYROLL.getBizType(), PAYROLL_ID);

        // 恢复为全额未冲销、已放款
        assertThat(settled.getOffsetAmount()).isEqualByComparingTo("0.000000");
        assertThat(settled.getBalanceAmount()).isEqualByComparingTo("100.000000");
        assertThat(settled.getStatus()).isEqualTo(LoanStatusEnum.PAID.getStatus());
        assertThat(settled.getOffsetAmount().add(settled.getBalanceAmount()))
                .isEqualByComparingTo(settled.getAmount());
        verify(finLoanMapper).updateById(settled);
        verify(finLoanOffsetMapper).deleteById(9L);
    }

    @Test
    void reverseOffset_noOffsets_isNoop() {
        when(finLoanOffsetMapper.selectListByBiz(LoanOffsetBizTypeEnum.PAYROLL.getBizType(), PAYROLL_ID))
                .thenReturn(List.of());

        finLoanService.reverseOffset(LoanOffsetBizTypeEnum.PAYROLL.getBizType(), PAYROLL_ID);

        verify(finLoanMapper, times(0)).updateById(any(ErpFinLoanDO.class));
    }

    @Test
    void getOutstandingBalance_sumsBalances() {
        when(finLoanMapper.selectListOutstanding(WORKER_ID)).thenReturn(List.of(
                loan(1L, "100", "20", "80", LoanStatusEnum.PARTIAL_OFFSET.getStatus()),
                loan(2L, "200", "0", "200", LoanStatusEnum.PAID.getStatus())));

        BigDecimal balance = finLoanService.getOutstandingBalance(WORKER_ID);

        assertThat(balance).isEqualByComparingTo("280.000000");
    }

    @Test
    void reverseLoanPayment_offsetExists_throwsWithActionableError() {
        when(finLoanMapper.selectByIdForUpdate(LOAN_ID)).thenReturn(
                loan(LOAN_ID, "1000.00", "300.00", "700.00",
                        LoanStatusEnum.PARTIAL_OFFSET.getStatus()),
                loan(LOAN_ID, "1000.00", "1000.00", "0.00",
                        LoanStatusEnum.SETTLED.getStatus()));

        assertThatThrownBy(() -> finLoanService.reverseLoanPayment(LOAN_ID, 77L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_FAIL_LOAN_OFFSET_EXISTS.getCode());
        assertThatThrownBy(() -> finLoanService.reverseLoanPayment(LOAN_ID, 77L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_FAIL_LOAN_OFFSET_EXISTS.getCode());
        verify(finLoanMapper, never()).update(isNull(), any());
    }

    // ========== 构造辅助 ==========

    @Test
    void deleteLoan_concurrentPaid_throws() {
        when(finLoanMapper.selectById(LOAN_ID)).thenReturn(loan(LOAN_ID, "1000.00", "0.00",
                "1000.00", LoanStatusEnum.PENDING.getStatus()));
        when(finLoanMapper.delete(any())).thenReturn(0);

        assertThatThrownBy(() -> finLoanService.deleteLoan(LOAN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", LOAN_DELETE_FAIL_STATUS.getCode());
    }

    private static LoanSaveReqVO buildCreateReqVO(String amount) {
        LoanSaveReqVO reqVO = new LoanSaveReqVO();
        reqVO.setBorrowerType(BorrowerTypeEnum.WORKER.getType());
        reqVO.setBorrowerId(WORKER_ID);
        reqVO.setLoanDate(LOAN_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static ErpFinLoanDO loan(Long id, String amount, String offset, String balance,
                                           Integer status) {
        return ErpFinLoanDO.builder()
                .id(id)
                .no("JZ" + id)
                .borrowerType(BorrowerTypeEnum.WORKER.getType())
                .borrowerId(WORKER_ID)
                .loanDate(LOAN_DATE)
                .amount(new BigDecimal(amount))
                .offsetAmount(new BigDecimal(offset))
                .balanceAmount(new BigDecimal(balance))
                .status(status)
                .build();
    }

}
