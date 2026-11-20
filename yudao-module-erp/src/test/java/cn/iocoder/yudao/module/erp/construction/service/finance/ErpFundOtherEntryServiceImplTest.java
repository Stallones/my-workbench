package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_DIRECTION_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_VOID_FAIL_STATUS;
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
 * {@link ErpFundOtherEntryServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpFundOtherEntryServiceImplTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final Long PROJECT_ID = 9L;
    private static final LocalDate ENTRY_DATE = LocalDate.of(2026, 11, 19);

    @Mock
    private ErpFinOtherEntryMapper otherEntryMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpFundOtherEntryServiceImpl fundOtherEntryService;

    @Test
    void createFundOtherEntry_incomeWithProject_success() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000001");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(200L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));

        Long id = fundOtherEntryService.createFundOtherEntry(otherEntryReq("IN", "100.00"));

        assertThat(id).isEqualTo(200L);
        ArgumentCaptor<ErpFinOtherEntryDO> captor =
                ArgumentCaptor.forClass(ErpFinOtherEntryDO.class);
        verify(otherEntryMapper).insert(captor.capture());
        ErpFinOtherEntryDO entry = captor.getValue();
        assertThat(entry.getNo()).isEqualTo("QT20261119000001");
        assertThat(entry.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(entry.getEntryDate()).isEqualTo(ENTRY_DATE);
        assertThat(entry.getDirection()).isEqualTo("IN");
        assertThat(entry.getAmount()).isEqualByComparingTo("100.000000");
        assertThat(entry.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(entry.getStatus()).isEqualTo(ErpFinOtherEntryMapper.STATUS_ACTIVE);
        verify(erpAdapter).validateAccount(ACCOUNT_ID);
        verify(projectService).validateProjectExists(PROJECT_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.OTHER_ENTRY),
                eq(200L), eq("CREATE"), isNull(),
                eq(ErpFinOtherEntryMapper.STATUS_ACTIVE), isNull(), isNull(), isNull());
    }

    @Test
    void createFundOtherEntry_withoutProject_skipsProjectValidate() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000002");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(201L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("OUT", "50.00");
        reqVO.setProjectId(null);

        Long id = fundOtherEntryService.createFundOtherEntry(reqVO);

        assertThat(id).isEqualTo(201L);
        verify(projectService, never()).validateProjectExists(any());
    }

    @Test
    void createFundOtherEntry_invalidDirection_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("SIDEWAYS", "100.00");

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_DIRECTION_INVALID.getCode());
        verifyNoInteractions(erpAdapter, projectService, noRedisDAO, documentEventService,
                otherEntryMapper);
    }

    @Test
    void createFundOtherEntry_amountInvalid_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "-1");

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_AMOUNT_INVALID.getCode());
        verifyNoInteractions(erpAdapter, projectService, noRedisDAO, documentEventService,
                otherEntryMapper);
    }

    @Test
    void createFundOtherEntry_amountRoundsToZero_throws() {
        // 0.0000004 归一化后为 0，必须拒绝
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "0.0000004");

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_AMOUNT_INVALID.getCode());
        verifyNoInteractions(erpAdapter, projectService, noRedisDAO, documentEventService,
                otherEntryMapper);
    }

    @Test
    void voidFundOtherEntry_success() {
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(200L)
                .status(ErpFinOtherEntryMapper.STATUS_ACTIVE)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(200L)).thenReturn(entry);

        fundOtherEntryService.voidFundOtherEntry(200L);

        assertThat(entry.getStatus()).isEqualTo(ErpFinOtherEntryMapper.STATUS_VOID);
        verify(otherEntryMapper).updateById(entry);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.OTHER_ENTRY),
                eq(200L), eq("VOID"), eq(ErpFinOtherEntryMapper.STATUS_ACTIVE),
                eq(ErpFinOtherEntryMapper.STATUS_VOID), isNull(), isNull(), isNull());
    }

    @Test
    void voidFundOtherEntry_notExists_throws() {
        when(otherEntryMapper.selectByIdForUpdate(200L)).thenReturn(null);

        assertThatThrownBy(() -> fundOtherEntryService.voidFundOtherEntry(200L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_NOT_EXISTS.getCode());
        verify(otherEntryMapper, never()).updateById(any(ErpFinOtherEntryDO.class));
        verifyNoInteractions(documentEventService);
    }

    @Test
    void voidFundOtherEntry_invalidStatus_throws() {
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(200L)
                .status(ErpFinOtherEntryMapper.STATUS_VOID)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(200L)).thenReturn(entry);

        assertThatThrownBy(() -> fundOtherEntryService.voidFundOtherEntry(200L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_VOID_FAIL_STATUS.getCode());
        verify(otherEntryMapper, never()).updateById(any(ErpFinOtherEntryDO.class));
        verifyNoInteractions(documentEventService);
    }

    private static FundOtherEntrySaveReqVO otherEntryReq(String direction, String amount) {
        FundOtherEntrySaveReqVO reqVO = new FundOtherEntrySaveReqVO();
        reqVO.setDirection(direction);
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setEntryDate(ENTRY_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setCategory("利息收入");
        reqVO.setCounterparty("某某单位");
        return reqVO;
    }

}
