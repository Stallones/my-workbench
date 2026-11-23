package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFundTransferServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpFundTransferServiceImplTest {

    private static final Long FROM_ACCOUNT_ID = 1L;
    private static final Long TO_ACCOUNT_ID = 2L;
    private static final LocalDate TRANSFER_DATE = LocalDate.of(2026, 11, 19);

    @Mock
    private ErpFinAccountTransferMapper accountTransferMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpFundBalanceGuard fundBalanceGuard;

    @InjectMocks
    private ErpFundTransferServiceImpl fundTransferService;

    @Test
    void createAccountTransfer_success() {
        when(noRedisDAO.generate(ErpNoRedisDAO.ACCOUNT_TRANSFER_NO_PREFIX))
                .thenReturn("ZZ20261119000001");
        doAnswer(invocation -> {
            ErpFinAccountTransferDO transfer = invocation.getArgument(0);
            transfer.setId(100L);
            return 1;
        }).when(accountTransferMapper).insert(any(ErpFinAccountTransferDO.class));

        Long id = fundTransferService.createAccountTransfer(transferReq("1000.00"));

        assertThat(id).isEqualTo(100L);
        ArgumentCaptor<ErpFinAccountTransferDO> captor =
                ArgumentCaptor.forClass(ErpFinAccountTransferDO.class);
        verify(accountTransferMapper).insert(captor.capture());
        ErpFinAccountTransferDO transfer = captor.getValue();
        assertThat(transfer.getNo()).isEqualTo("ZZ20261119000001");
        assertThat(transfer.getFromAccountId()).isEqualTo(FROM_ACCOUNT_ID);
        assertThat(transfer.getToAccountId()).isEqualTo(TO_ACCOUNT_ID);
        assertThat(transfer.getTransferDate()).isEqualTo(TRANSFER_DATE);
        assertThat(transfer.getAmount()).isEqualByComparingTo("1000.000000");
        assertThat(transfer.getStatus()).isEqualTo(ErpFinAccountTransferMapper.STATUS_ACTIVE);
        verify(erpAdapter).validateAccount(FROM_ACCOUNT_ID);
        verify(erpAdapter).validateAccount(TO_ACCOUNT_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER),
                eq(100L), eq("CREATE"), isNull(),
                eq(ErpFinAccountTransferMapper.STATUS_ACTIVE), isNull(), isNull(), isNull());
    }

    @Test
    void createAccountTransfer_sameAccount_throws() {
        FundAccountTransferSaveReqVO reqVO = transferReq("1000.00");
        reqVO.setToAccountId(FROM_ACCOUNT_ID);

        assertThatThrownBy(() -> fundTransferService.createAccountTransfer(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT.getCode());
        verifyNoInteractions(erpAdapter, noRedisDAO, documentEventService, accountTransferMapper);
    }

    @Test
    void createAccountTransfer_amountInvalid_throws() {
        FundAccountTransferSaveReqVO reqVO = transferReq("0");

        assertThatThrownBy(() -> fundTransferService.createAccountTransfer(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID.getCode());
        verifyNoInteractions(erpAdapter, noRedisDAO, documentEventService, accountTransferMapper);
    }

    @Test
    void createAccountTransfer_amountRoundsToZero_throws() {
        // 0.0000004 按落库精度 HALF_UP 归一化后为 0，必须拒绝，不能生成 0 元生效转账
        FundAccountTransferSaveReqVO reqVO = transferReq("0.0000004");

        assertThatThrownBy(() -> fundTransferService.createAccountTransfer(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID.getCode());
        verifyNoInteractions(erpAdapter, noRedisDAO, documentEventService, accountTransferMapper);
    }

    @Test
    void voidAccountTransfer_success() {
        ErpFinAccountTransferDO transfer = ErpFinAccountTransferDO.builder()
                .id(100L)
                .status(ErpFinAccountTransferMapper.STATUS_ACTIVE)
                .build();
        when(accountTransferMapper.selectByIdForUpdate(100L)).thenReturn(transfer);

        fundTransferService.voidAccountTransfer(100L);

        assertThat(transfer.getStatus()).isEqualTo(ErpFinAccountTransferMapper.STATUS_VOID);
        verify(accountTransferMapper).updateById(transfer);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER),
                eq(100L), eq("VOID"), eq(ErpFinAccountTransferMapper.STATUS_ACTIVE),
                eq(ErpFinAccountTransferMapper.STATUS_VOID), isNull(), isNull(), isNull());
    }

    @Test
    void voidAccountTransfer_notExists_throws() {
        when(accountTransferMapper.selectByIdForUpdate(100L)).thenReturn(null);

        assertThatThrownBy(() -> fundTransferService.voidAccountTransfer(100L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_TRANSFER_NOT_EXISTS.getCode());
        verify(accountTransferMapper, never()).updateById(any(ErpFinAccountTransferDO.class));
        verifyNoInteractions(documentEventService);
    }

    @Test
    void voidAccountTransfer_invalidStatus_throws() {
        ErpFinAccountTransferDO transfer = ErpFinAccountTransferDO.builder()
                .id(100L)
                .status(ErpFinAccountTransferMapper.STATUS_VOID)
                .build();
        when(accountTransferMapper.selectByIdForUpdate(100L)).thenReturn(transfer);

        assertThatThrownBy(() -> fundTransferService.voidAccountTransfer(100L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS.getCode());
        verify(accountTransferMapper, never()).updateById(any(ErpFinAccountTransferDO.class));
        verifyNoInteractions(documentEventService);
    }

    private static FundAccountTransferSaveReqVO transferReq(String amount) {
        FundAccountTransferSaveReqVO reqVO = new FundAccountTransferSaveReqVO();
        reqVO.setFromAccountId(FROM_ACCOUNT_ID);
        reqVO.setToAccountId(TO_ACCOUNT_ID);
        reqVO.setTransferDate(TRANSFER_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

}
