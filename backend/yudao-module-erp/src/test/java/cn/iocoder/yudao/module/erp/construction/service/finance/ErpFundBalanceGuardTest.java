package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundLedgerSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFundBalanceGuard} 的单元测试（FIN-2 期初日期闸门 + 公户余额闸门）。
 */
@ExtendWith(MockitoExtension.class)
class ErpFundBalanceGuardTest {

    private static final Long ACCOUNT_A = 10L;
    private static final Long ACCOUNT_B = 20L;
    private static final LocalDate OPENING_DATE = LocalDate.of(2026, 12, 15);

    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpFundLedgerService fundLedgerService;
    @Mock
    private ErpFinAccountOpeningMapper accountOpeningMapper;

    @InjectMocks
    private ErpFundBalanceGuard fundBalanceGuard;

    @Test
    void validateSufficient_rejectsBizDateBeforeOpening_forPublicAccount() {
        ErpAccountDO account = ErpAccountDO.builder()
                .id(ACCOUNT_A).name("公户A").accountType("PUBLIC").build();
        when(erpAdapter.getAccountForUpdate(ACCOUNT_A)).thenReturn(account);
        when(erpAdapter.getAccount(ACCOUNT_A)).thenReturn(account);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_A)).thenReturn(opening(ACCOUNT_A, OPENING_DATE));

        assertThatThrownBy(() -> fundBalanceGuard.validateSufficient(
                ACCOUNT_A, new BigDecimal("500.00"), LocalDate.of(2026, 12, 12)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING.getCode())
                .hasMessageContaining("公户A")
                .hasMessageContaining("2026-12-15")
                .hasMessageContaining("2026-12-12");

        verifyNoInteractions(fundLedgerService);
    }

    @Test
    void validateSufficient_rejectsBizDateBeforeOpening_forPrivateAccount() {
        ErpAccountDO account = ErpAccountDO.builder()
                .id(ACCOUNT_A).name("私户张三").accountType("PRIVATE").build();
        when(erpAdapter.getAccountForUpdate(ACCOUNT_A)).thenReturn(account);
        when(erpAdapter.getAccount(ACCOUNT_A)).thenReturn(account);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_A)).thenReturn(opening(ACCOUNT_A, OPENING_DATE));

        assertThatThrownBy(() -> fundBalanceGuard.validateSufficient(
                ACCOUNT_A, new BigDecimal("500.00"), LocalDate.of(2026, 12, 14)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING.getCode())
                .hasMessageContaining("私户张三");

        verifyNoInteractions(fundLedgerService);
    }

    @Test
    void validateSufficient_allowsBizDateOnOrAfterOpening_andChecksPublicBalance() {
        ErpAccountDO account = ErpAccountDO.builder()
                .id(ACCOUNT_A).name("公户A").accountType("PUBLIC").build();
        when(erpAdapter.getAccountForUpdate(ACCOUNT_A)).thenReturn(account);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_A)).thenReturn(opening(ACCOUNT_A, OPENING_DATE));
        FundLedgerSummaryRespVO summary = new FundLedgerSummaryRespVO();
        summary.setBalance(new BigDecimal("100.00"));
        when(fundLedgerService.getFundLedgerSummary(any(FundLedgerSummaryReqVO.class))).thenReturn(summary);

        assertThatThrownBy(() -> fundBalanceGuard.validateSufficient(
                ACCOUNT_A, new BigDecimal("500.00"), OPENING_DATE))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_PUBLIC_ACCOUNT_BALANCE_INSUFFICIENT.getCode());
    }

    @Test
    void validateAccountFlowDate_rejectsBizDateBeforeOpening() {
        ErpAccountDO account = ErpAccountDO.builder()
                .id(ACCOUNT_A).name("公户A").accountType("PUBLIC").build();
        when(erpAdapter.getAccountForUpdate(ACCOUNT_A)).thenReturn(account);
        when(erpAdapter.getAccount(ACCOUNT_A)).thenReturn(account);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_A)).thenReturn(opening(ACCOUNT_A, OPENING_DATE));

        assertThatThrownBy(() -> fundBalanceGuard.validateAccountFlowDate(
                ACCOUNT_A, LocalDate.of(2026, 12, 1)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING.getCode());

        verify(erpAdapter).getAccountForUpdate(ACCOUNT_A);
    }

    @Test
    void validateTransfer_locksAccountsInAscendingOrder_andRejectsEitherAccountBeforeOpening() {
        ErpAccountDO fromAccount = ErpAccountDO.builder()
                .id(ACCOUNT_B).name("转出私户").accountType("PRIVATE").build();
        ErpAccountDO toAccount = ErpAccountDO.builder()
                .id(ACCOUNT_A).name("转入公户").accountType("PUBLIC").build();
        when(erpAdapter.getAccountForUpdate(ACCOUNT_A)).thenReturn(toAccount);
        when(erpAdapter.getAccountForUpdate(ACCOUNT_B)).thenReturn(fromAccount);
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_B)).thenReturn(opening(ACCOUNT_B, LocalDate.of(2026, 12, 1)));
        when(accountOpeningMapper.selectByAccountId(ACCOUNT_A)).thenReturn(opening(ACCOUNT_A, OPENING_DATE));
        when(erpAdapter.getAccount(ACCOUNT_A)).thenReturn(toAccount);

        assertThatThrownBy(() -> fundBalanceGuard.validateTransfer(
                ACCOUNT_B, ACCOUNT_A, new BigDecimal("100.00"), LocalDate.of(2026, 12, 10)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_BIZ_DATE_BEFORE_ACCOUNT_OPENING.getCode())
                .hasMessageContaining("转入公户");

        InOrder lockOrder = inOrder(erpAdapter);
        lockOrder.verify(erpAdapter).getAccountForUpdate(ACCOUNT_A);
        lockOrder.verify(erpAdapter).getAccountForUpdate(ACCOUNT_B);
    }

    private static ErpFinAccountOpeningDO opening(Long accountId, LocalDate openingDate) {
        return ErpFinAccountOpeningDO.builder()
                .id(1L)
                .accountId(accountId)
                .openingDate(openingDate)
                .openingBalance(BigDecimal.ZERO)
                .build();
    }

}
