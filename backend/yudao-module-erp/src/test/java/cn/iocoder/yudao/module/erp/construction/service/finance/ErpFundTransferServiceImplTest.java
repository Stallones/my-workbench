package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundAccountTransferSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountTransferDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountTransferMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_FEE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_SAME_ACCOUNT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_ACCOUNT_TRANSFER_VOID_FAIL_STATUS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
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
    private ErpDocumentAttachmentService documentAttachmentService;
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
        assertThat(transfer.getFeeAmount()).isEqualByComparingTo("0.000000");
        assertThat(transfer.getStatus()).isEqualTo(ErpFinAccountTransferMapper.STATUS_ACTIVE);
        verify(erpAdapter).validateAccount(FROM_ACCOUNT_ID);
        verify(erpAdapter).validateAccount(TO_ACCOUNT_ID);
        verify(fundBalanceGuard).validateTransfer(eq(FROM_ACCOUNT_ID), eq(TO_ACCOUNT_ID),
                eq(new BigDecimal("1000.000000")), eq(TRANSFER_DATE));
        verify(documentEventService).record(eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER),
                eq(100L), eq("CREATE"), isNull(),
                eq(ErpFinAccountTransferMapper.STATUS_ACTIVE), isNull(), isNull(), isNull());
        verifyNoInteractions(documentAttachmentService);
    }

    @Test
    void createAccountTransfer_withBankDetailsFeeAndReceipts_success() {
        ErpAccountDO fromAccount = ErpAccountDO.builder()
                .id(FROM_ACCOUNT_ID)
                .name("建行基本户")
                .accountType("PUBLIC")
                .accountHolderName("某某营业部")
                .bankAccountNo("42050123456700000123")
                .bankName("中国建设银行")
                .bankBranchName("中国建设银行沙洋支行")
                .bankProvince("湖北省")
                .bankCity("沙洋县")
                .bankUnionNo("105537000012")
                .build();
        ErpAccountDO toAccount = ErpAccountDO.builder()
                .id(TO_ACCOUNT_ID)
                .name("张三农行卡")
                .accountType("PRIVATE")
                .accountHolderName("张三")
                .bankAccountNo("6228480012345678901")
                .bankName("中国农业银行")
                .bankBranchName("中国农业银行股份有限公司沙洋县支行")
                .bankProvince("湖北省")
                .bankCity("沙洋县")
                .bankUnionNo("103537000088")
                .build();
        when(erpAdapter.getAccount(FROM_ACCOUNT_ID)).thenReturn(fromAccount);
        when(erpAdapter.getAccount(TO_ACCOUNT_ID)).thenReturn(toAccount);
        when(noRedisDAO.generate(ErpNoRedisDAO.ACCOUNT_TRANSFER_NO_PREFIX))
                .thenReturn("ZZ20261119000002");
        doAnswer(invocation -> {
            ErpFinAccountTransferDO transfer = invocation.getArgument(0);
            transfer.setId(101L);
            return 1;
        }).when(accountTransferMapper).insert(any(ErpFinAccountTransferDO.class));

        FundAccountTransferSaveReqVO reqVO = transferReq("100000.00");
        reqVO.setFeeAmount(new BigDecimal("15.50"));
        reqVO.setPurpose(" 劳务费 ");
        reqVO.setBankTxnNo(" CCB202612290001 ");
        reqVO.setReceiptUrls(List.of("https://cdn.example.com/receipt1.png", "  "));

        Long id = fundTransferService.createAccountTransfer(reqVO);

        assertThat(id).isEqualTo(101L);
        verify(fundBalanceGuard).validateTransfer(eq(FROM_ACCOUNT_ID), eq(TO_ACCOUNT_ID),
                eq(new BigDecimal("100015.500000")), eq(TRANSFER_DATE));
        ArgumentCaptor<ErpFinAccountTransferDO> captor =
                ArgumentCaptor.forClass(ErpFinAccountTransferDO.class);
        verify(accountTransferMapper).insert(captor.capture());
        ErpFinAccountTransferDO saved = captor.getValue();
        assertThat(saved.getFeeAmount()).isEqualByComparingTo("15.500000");
        assertThat(saved.getPurpose()).isEqualTo("劳务费");
        assertThat(saved.getBankTxnNo()).isEqualTo("CCB202612290001");
        assertThat(saved.getCrossBank()).isTrue();
        assertThat(saved.getFromAccountHolderName()).isEqualTo("某某营业部");
        assertThat(saved.getFromBankAccountNo()).isEqualTo("42050123456700000123");
        assertThat(saved.getFromBankName()).isEqualTo("中国建设银行");
        assertThat(saved.getToAccountHolderName()).isEqualTo("张三");
        assertThat(saved.getToBankAccountNo()).isEqualTo("6228480012345678901");
        assertThat(saved.getToBankName()).isEqualTo("中国农业银行");
        assertThat(saved.getToBankUnionNo()).isEqualTo("103537000088");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DocumentAttachmentCreateReq>> attCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(documentAttachmentService).appendAll(
                eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER), eq(101L), attCaptor.capture());
        assertThat(attCaptor.getValue()).hasSize(1);
        assertThat(attCaptor.getValue().get(0).fileUrl()).isEqualTo("https://cdn.example.com/receipt1.png");
    }

    @Test
    void createAccountTransfer_negativeFee_throws() {
        FundAccountTransferSaveReqVO reqVO = transferReq("1000.00");
        reqVO.setFeeAmount(new BigDecimal("-1.00"));

        assertThatThrownBy(() -> fundTransferService.createAccountTransfer(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_ACCOUNT_TRANSFER_FEE_INVALID.getCode());
        verifyNoInteractions(erpAdapter, noRedisDAO, documentEventService, accountTransferMapper,
                documentAttachmentService);
    }

    @Test
    void getAccountTransfer_returnsSnapshotAndReceipts() {
        ErpFinAccountTransferDO transfer = ErpFinAccountTransferDO.builder()
                .id(101L)
                .no("ZZ20261119000002")
                .fromAccountId(FROM_ACCOUNT_ID)
                .toAccountId(TO_ACCOUNT_ID)
                .transferDate(TRANSFER_DATE)
                .amount(new BigDecimal("500.000000"))
                .feeAmount(new BigDecimal("2.000000"))
                .purpose("备用金")
                .bankTxnNo("TXN001")
                .crossBank(false)
                .fromBankName("中国建设银行")
                .toBankName("中国建设银行")
                .status(ErpFinAccountTransferMapper.STATUS_ACTIVE)
                .build();
        when(accountTransferMapper.selectById(101L)).thenReturn(transfer);
        when(erpAdapter.getAccountMap(anyCollection())).thenReturn(Map.of(
                FROM_ACCOUNT_ID, ErpAccountDO.builder().id(FROM_ACCOUNT_ID).name("建行公户").accountType("PUBLIC").build(),
                TO_ACCOUNT_ID, ErpAccountDO.builder().id(TO_ACCOUNT_ID).name("建行私户").accountType("PRIVATE").build()));
        when(documentAttachmentService.listUrlsByBizIds(
                eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER), anyCollection()))
                .thenReturn(Map.of(101L, List.of("https://cdn.example.com/r1.png")));

        FundAccountTransferRespVO resp = fundTransferService.getAccountTransfer(101L);

        assertThat(resp).isNotNull();
        assertThat(resp.getFromAccountName()).isEqualTo("建行公户");
        assertThat(resp.getFromAccountType()).isEqualTo("PUBLIC");
        assertThat(resp.getToAccountName()).isEqualTo("建行私户");
        assertThat(resp.getToAccountType()).isEqualTo("PRIVATE");
        assertThat(resp.getFeeAmount()).isEqualByComparingTo("2.000000");
        assertThat(resp.getReceiptUrls()).containsExactly("https://cdn.example.com/r1.png");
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

        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.ACCOUNT_TRANSFER, 100L);
        verify(accountTransferMapper).deleteById(100L);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.ACCOUNT_TRANSFER),
                eq(100L), eq("DELETE"), eq(ErpFinAccountTransferMapper.STATUS_ACTIVE),
                isNull(), isNull(), isNull(), isNull());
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
