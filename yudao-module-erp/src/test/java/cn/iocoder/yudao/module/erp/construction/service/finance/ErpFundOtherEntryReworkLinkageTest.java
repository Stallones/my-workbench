package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.fundledger.FundOtherEntrySaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOtherEntryDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOtherEntryMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngReworkService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFundOtherEntryServiceImpl} 与返工赔款联动测试
 *
 * 覆盖：REWORK_CLAIM 收入登记时回写返工单赔款、作废时反冲。
 */
@ExtendWith(MockitoExtension.class)
class ErpFundOtherEntryReworkLinkageTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final Long PROJECT_ID = 9L;
    private static final Long REWORK_ID = 77L;
    private static final Long ENTRY_ID = 206L;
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
    void reworkClaimIncome_linksAndReversesDeductClaim() {
        // 1. 创建 REWORK_CLAIM 收入：回写返工单累计赔款
        when(noRedisDAO.generate(ErpNoRedisDAO.OTHER_ENTRY_NO_PREFIX))
                .thenReturn("QT20261119000009");
        doAnswer(invocation -> {
            ErpFinOtherEntryDO entry = invocation.getArgument(0);
            entry.setId(ENTRY_ID);
            return 1;
        }).when(otherEntryMapper).insert(any(ErpFinOtherEntryDO.class));

        fundOtherEntryService.createFundOtherEntry(reworkClaimReq());

        verify(reworkService).addDeductClaim(REWORK_ID, DocumentBizTypeConstants.OTHER_ENTRY,
                ENTRY_ID, new BigDecimal("300.000000"));
        // 2. 作废收入：反冲返工单累计赔款
        ErpFinOtherEntryDO entry = ErpFinOtherEntryDO.builder()
                .id(ENTRY_ID)
                .direction("IN")
                .bizType("REWORK_CLAIM")
                .bizId(REWORK_ID)
                .amount(new BigDecimal("300.000000"))
                .status(ErpFinOtherEntryMapper.STATUS_ACTIVE)
                .build();
        when(otherEntryMapper.selectByIdForUpdate(ENTRY_ID)).thenReturn(entry);

        fundOtherEntryService.voidFundOtherEntry(ENTRY_ID);

        verify(reworkService).reverseDeductClaim(REWORK_ID, DocumentBizTypeConstants.OTHER_ENTRY,
                ENTRY_ID, new BigDecimal("300.000000"));
        assertThat(entry.getStatus()).isEqualTo(ErpFinOtherEntryMapper.STATUS_VOID);
    }

    private static FundOtherEntrySaveReqVO reworkClaimReq() {
        FundOtherEntrySaveReqVO reqVO = new FundOtherEntrySaveReqVO();
        reqVO.setDirection("IN");
        reqVO.setAccountId(ACCOUNT_ID);
        reqVO.setEntryDate(ENTRY_DATE);
        reqVO.setAmount(new BigDecimal("300.00"));
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setCategory("返工赔款");
        reqVO.setCounterparty("某某材料商");
        reqVO.setBizType("REWORK_CLAIM");
        reqVO.setBizId(REWORK_ID);
        return reqVO;
    }

}
