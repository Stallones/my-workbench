package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_BIZ_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_BIZ_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_COST_PROJECT_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_COST_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_DIRECTION_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_REFUND_BIZ_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_OTHER_ENTRY_REFUND_EXCEED;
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
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpEngReworkService reworkService;
    @Mock
    private ErpFundBalanceGuard fundBalanceGuard;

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
        verify(fundBalanceGuard).validateAccountFlowDate(ACCOUNT_ID, ENTRY_DATE);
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
        verify(fundBalanceGuard).validateSufficient(ACCOUNT_ID, new BigDecimal("50.000000"), ENTRY_DATE);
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

        verify(otherEntryMapper).deleteById(200L);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.OTHER_ENTRY),
                eq(200L), eq("DELETE"), eq(ErpFinOtherEntryMapper.STATUS_ACTIVE),
                isNull(), isNull(), isNull(), isNull());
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

    // ========== 入成本开关 ==========

    @Test
    void createFundOtherEntry_outIncludeCostWithoutProject_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("OUT", "100.00");
        reqVO.setProjectId(null);
        reqVO.setIncludeInCost(true);
        reqVO.setCostType("MACHINE");

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_COST_PROJECT_REQUIRED.getCode());
        verifyNoInteractions(otherEntryMapper, projectCostService);
    }

    @Test
    void createFundOtherEntry_outIncludeCostInvalidCostType_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("OUT", "100.00");
        reqVO.setIncludeInCost(true);
        reqVO.setCostType("SUBCONTRACT");

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_COST_TYPE_INVALID.getCode());
        verifyNoInteractions(otherEntryMapper, projectCostService);
    }

    @Test
    void createFundOtherEntry_outIncludeCost_writesProjectCost() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000003");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(203L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("OUT", "88.00");
        reqVO.setIncludeInCost(true);
        reqVO.setCostType("MACHINE");

        Long id = fundOtherEntryService.createFundOtherEntry(reqVO);

        assertThat(id).isEqualTo(203L);
        ArgumentCaptor<ErpFinOtherEntryDO> entryCaptor = ArgumentCaptor.forClass(ErpFinOtherEntryDO.class);
        verify(otherEntryMapper).insert(entryCaptor.capture());
        assertThat(entryCaptor.getValue().getIncludeInCost()).isTrue();
        assertThat(entryCaptor.getValue().getCostType()).isEqualTo("MACHINE");
        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(costCaptor.capture());
        ProjectCostSaveReqVO cost = costCaptor.getValue();
        assertThat(cost.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(cost.getCostType()).isEqualTo("MACHINE");
        assertThat(cost.getSourceType()).isEqualTo(DocumentBizTypeConstants.OTHER_ENTRY);
        assertThat(cost.getSourceId()).isEqualTo(203L);
        assertThat(cost.getSourceItemId()).isZero();
        assertThat(cost.getPostingVersion()).isZero();
        assertThat(cost.getAmount()).isEqualByComparingTo("88.000000");
        assertThat(cost.getBusinessDate()).isEqualTo(ENTRY_DATE);
    }

    @Test
    void createFundOtherEntry_incomeIncludeCost_neverWritesCost() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000004");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(204L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setIncludeInCost(true);
        reqVO.setCostType("EXPENSE");

        fundOtherEntryService.createFundOtherEntry(reqVO);

        ArgumentCaptor<ErpFinOtherEntryDO> captor = ArgumentCaptor.forClass(ErpFinOtherEntryDO.class);
        verify(otherEntryMapper).insert(captor.capture());
        assertThat(captor.getValue().getIncludeInCost()).isFalse();
        assertThat(captor.getValue().getCostType()).isNull();
        verifyNoInteractions(projectCostService, purchaseReturnMapper);
    }

    // ========== 采购退货现金退款 ==========

    @Test
    void createFundOtherEntry_purchaseReturnRefund_incrementsRefundPrice() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000005");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(205L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));
        when(purchaseReturnMapper.selectByIdForUpdate(900L))
                .thenReturn(purchaseReturn(900L, ErpAuditStatus.APPROVE.getStatus(),
                        "500.00", "100.00"));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setBizType(DocumentBizTypeConstants.PURCHASE_RETURN);
        reqVO.setBizId(900L);

        Long id = fundOtherEntryService.createFundOtherEntry(reqVO);

        assertThat(id).isEqualTo(205L);
        ArgumentCaptor<ErpPurchaseReturnDO> captor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateById(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(900L);
        assertThat(captor.getValue().getRefundPrice()).isEqualByComparingTo("200.000000");
        verifyNoInteractions(projectCostService);
    }

    @Test
    void createFundOtherEntry_purchaseReturnRefundExceed_throws() {
        when(purchaseReturnMapper.selectByIdForUpdate(900L))
                .thenReturn(purchaseReturn(900L, ErpAuditStatus.APPROVE.getStatus(),
                        "500.00", "450.00"));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setBizType(DocumentBizTypeConstants.PURCHASE_RETURN);
        reqVO.setBizId(900L);

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_REFUND_EXCEED.getCode());
        verify(otherEntryMapper, never()).insert(any(ErpFinOtherEntryDO.class));
        verify(purchaseReturnMapper, never()).updateById(any(ErpPurchaseReturnDO.class));
    }

    @Test
    void createFundOtherEntry_purchaseReturnNotApproved_throws() {
        when(purchaseReturnMapper.selectByIdForUpdate(900L))
                .thenReturn(purchaseReturn(900L, ErpAuditStatus.PROCESS.getStatus(),
                        "500.00", "0.00"));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setBizType(DocumentBizTypeConstants.PURCHASE_RETURN);
        reqVO.setBizId(900L);

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_REFUND_BIZ_INVALID.getCode());
        verify(otherEntryMapper, never()).insert(any(ErpFinOtherEntryDO.class));
    }

    @Test
    void createFundOtherEntry_purchaseReturnMissingBizId_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setBizType(DocumentBizTypeConstants.PURCHASE_RETURN);

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_BIZ_REQUIRED.getCode());
        verifyNoInteractions(purchaseReturnMapper, otherEntryMapper);
    }

    @Test
    void createFundOtherEntry_outWithBizType_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("OUT", "100.00");
        reqVO.setBizType(DocumentBizTypeConstants.PURCHASE_RETURN);
        reqVO.setBizId(900L);

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_BIZ_TYPE_INVALID.getCode());
        verifyNoInteractions(purchaseReturnMapper, otherEntryMapper);
    }

    @Test
    void createFundOtherEntry_invalidBizType_throws() {
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "100.00");
        reqVO.setBizType("SALE_RETURN");
        reqVO.setBizId(1L);

        assertThatThrownBy(() -> fundOtherEntryService.createFundOtherEntry(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_BIZ_TYPE_INVALID.getCode());
        verifyNoInteractions(purchaseReturnMapper, otherEntryMapper);
    }

    @Test
    void createFundOtherEntry_reworkClaim_linksDeductClaim() {
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000006");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(206L);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));
        FundOtherEntrySaveReqVO reqVO = otherEntryReq("IN", "300.00");
        reqVO.setBizType("REWORK_CLAIM");
        reqVO.setBizId(77L);

        fundOtherEntryService.createFundOtherEntry(reqVO);

        ArgumentCaptor<ErpFinOtherEntryDO> captor = ArgumentCaptor.forClass(ErpFinOtherEntryDO.class);
        verify(otherEntryMapper).insert(captor.capture());
        assertThat(captor.getValue().getBizType()).isEqualTo("REWORK_CLAIM");
        assertThat(captor.getValue().getBizId()).isEqualTo(77L);
        verify(reworkService).addDeductClaim(77L, DocumentBizTypeConstants.OTHER_ENTRY,
                206L, new BigDecimal("300.000000"));
        verifyNoInteractions(purchaseReturnMapper, projectCostService);
    }

    // ========== 作废反冲 ==========

    @Test
    void voidFundOtherEntry_costEntry_reversesCost() {
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(207L)
                .direction("OUT")
                .includeInCost(true)
                .costType("MATERIAL")
                .projectId(PROJECT_ID)
                .amount(new BigDecimal("66.000000"))
                .status(ErpFinOtherEntryMapper.STATUS_ACTIVE)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(207L)).thenReturn(entry);

        fundOtherEntryService.voidFundOtherEntry(207L);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.OTHER_ENTRY, 207L);
        verify(otherEntryMapper).deleteById(207L);
    }

    @Test
    void voidFundOtherEntry_purchaseReturnRefund_deductsRefundPrice() {
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(208L)
                .direction("IN")
                .bizType(DocumentBizTypeConstants.PURCHASE_RETURN)
                .bizId(900L)
                .amount(new BigDecimal("100.000000"))
                .status(ErpFinOtherEntryMapper.STATUS_ACTIVE)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(208L)).thenReturn(entry);
        when(purchaseReturnMapper.selectByIdForUpdate(900L))
                .thenReturn(purchaseReturn(900L, ErpAuditStatus.APPROVE.getStatus(),
                        "500.00", "300.00"));

        fundOtherEntryService.voidFundOtherEntry(208L);

        ArgumentCaptor<ErpPurchaseReturnDO> captor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateById(captor.capture());
        assertThat(captor.getValue().getRefundPrice()).isEqualByComparingTo("200.000000");
        verifyNoInteractions(projectCostService);
    }

    @Test
    void voidFundOtherEntry_purchaseReturnRefundExceed_throws() {
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(209L)
                .direction("IN")
                .bizType(DocumentBizTypeConstants.PURCHASE_RETURN)
                .bizId(900L)
                .amount(new BigDecimal("100.000000"))
                .status(ErpFinOtherEntryMapper.STATUS_ACTIVE)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(209L)).thenReturn(entry);
        when(purchaseReturnMapper.selectByIdForUpdate(900L))
                .thenReturn(purchaseReturn(900L, ErpAuditStatus.APPROVE.getStatus(),
                        "500.00", "50.00"));

        assertThatThrownBy(() -> fundOtherEntryService.voidFundOtherEntry(209L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_OTHER_ENTRY_REFUND_EXCEED.getCode());
        verify(otherEntryMapper, never()).updateById(any(ErpFinOtherEntryDO.class));
        verify(purchaseReturnMapper, never()).updateById(any(ErpPurchaseReturnDO.class));
    }

    private static ErpPurchaseReturnDO purchaseReturn(Long id, Integer status,
                                                      String totalPrice, String refundPrice) {
        return ErpPurchaseReturnDO.builder()
                .id(id)
                .status(status)
                .totalPrice(new BigDecimal(totalPrice))
                .refundPrice(new BigDecimal(refundPrice))
                .build();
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
