package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionAdjustmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionReleaseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionSettleReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.retention.RetentionQuickReleaseReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionAdjustmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionRateDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionReleaseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionAdjustmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionRateMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionReleaseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.DueDateSourceEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionAdjustmentTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionDocStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionReleaseTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinRetentionServiceImpl} 的单元测试：
 * 比率按期间 upsert、台账增减、余额非负、释放/调整/竣工结算（P2b）
 */
@ExtendWith(MockitoExtension.class)
class ErpFinRetentionServiceImplTest {

    static {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                ErpFinRetentionReleaseDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long RETENTION_ID = 3L;
    private static final Long RATE_ID = 4L;
    private static final Long RELEASE_ID = 11L;
    private static final Long ADJUSTMENT_ID = 12L;
    private static final Long RECEIVABLE_ID = 13L;
    private static final String PERIOD_YM = "2026-11";
    private static final String RELEASE_NO = "ZBS20261118000001";
    private static final String ADJUSTMENT_NO = "ZBTZ20261118000001";
    private static final LocalDate RELEASE_DATE = LocalDate.of(2027, 6, 30);
    private static final LocalDate DUE_DATE = LocalDate.of(2027, 7, 30);

    @Mock
    private ErpFinRetentionMapper retentionMapper;
    @Mock
    private ErpFinRetentionRateMapper retentionRateMapper;
    @Mock
    private ErpFinRetentionReleaseMapper retentionReleaseMapper;
    @Mock
    private ErpFinRetentionAdjustmentMapper retentionAdjustmentMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpFinReceivableService receivableService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpFinRetentionServiceImpl retentionService;

    @Test
    void saveRetentionRate_existingPeriod_updatesInsteadOfInsert() {
        ErpFinRetentionRateDO existing = ErpFinRetentionRateDO.builder()
                .id(RATE_ID)
                .periodYm(PERIOD_YM)
                .rate(new BigDecimal("0.03"))
                .status(0)
                .remark("旧备注")
                .build();
        when(retentionRateMapper.selectByPeriodForUpdate(PERIOD_YM)).thenReturn(existing);

        Long id = retentionService.saveRetentionRate(rateReq(PERIOD_YM, "0.05", null, "新备注"));

        assertThat(id).isEqualTo(RATE_ID);
        InOrder inOrder = inOrder(retentionRateMapper);
        inOrder.verify(retentionRateMapper).lockPeriod(PERIOD_YM);
        inOrder.verify(retentionRateMapper).selectByPeriodForUpdate(PERIOD_YM);
        ArgumentCaptor<ErpFinRetentionRateDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionRateDO.class);
        verify(retentionRateMapper).updateById(captor.capture());
        assertThat(captor.getValue().getRate()).isEqualByComparingTo("0.050000");
        assertThat(captor.getValue().getStatus()).isZero();
        assertThat(captor.getValue().getRemark()).isEqualTo("新备注");
        verify(retentionRateMapper, never()).insert(any(ErpFinRetentionRateDO.class));
    }

    @Test
    void saveRetentionRate_newPeriod_inserts() {
        when(retentionRateMapper.selectByPeriodForUpdate(PERIOD_YM)).thenReturn(null);

        retentionService.saveRetentionRate(rateReq(PERIOD_YM, "0.03", null, null));

        InOrder inOrder = inOrder(retentionRateMapper);
        inOrder.verify(retentionRateMapper).lockPeriod(PERIOD_YM);
        inOrder.verify(retentionRateMapper).selectByPeriodForUpdate(PERIOD_YM);
        ArgumentCaptor<ErpFinRetentionRateDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionRateDO.class);
        verify(retentionRateMapper).insert(captor.capture());
        assertThat(captor.getValue().getPeriodYm()).isEqualTo(PERIOD_YM);
        assertThat(captor.getValue().getRate()).isEqualByComparingTo("0.030000");
        assertThat(captor.getValue().getStatus()).isZero();
    }

    @Test
    void saveRetentionRate_concurrentInsertConflict_throwsExists() {
        when(retentionRateMapper.selectByPeriodForUpdate(PERIOD_YM)).thenReturn(null);
        when(retentionRateMapper.insert(any(ErpFinRetentionRateDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate period"));

        assertThatThrownBy(() -> retentionService.saveRetentionRate(rateReq(PERIOD_YM, "0.03", null, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RATE_EXISTS.getCode());
        verify(retentionRateMapper).lockPeriod(PERIOD_YM);
    }

    @Test
    void saveRetentionRate_rateOutOfRange_throws() {
        assertThatThrownBy(() -> retentionService.saveRetentionRate(
                rateReq(PERIOD_YM, "1.2", null, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RATE_INVALID.getCode());
        verify(retentionRateMapper, never()).insert(any(ErpFinRetentionRateDO.class));
    }

    @Test
    void saveRetentionRate_periodMalformed_throws() {
        assertThatThrownBy(() -> retentionService.saveRetentionRate(
                rateReq("2026/11", "0.03", null, null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RATE_INVALID.getCode());
    }

    @Test
    void addRetained_increasesRetainedAndBalance() {
        ErpFinRetentionDO retention = retention("0", "0", "0");
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(contract());
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(retention);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        ErpFinRetentionDO result = retentionService.addRetained(CONTRACT_ID, new BigDecimal("1500"));

        assertThat(result.getRetainedAmount()).isEqualByComparingTo("1500.000000");
        assertThat(result.getBalanceAmount()).isEqualByComparingTo("1500.000000");
        verify(retentionMapper).updateById(retention);
    }

    @Test
    void addRetained_negativeAmount_throws() {
        ErpFinRetentionDO retention = retention("0", "0", "0");
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(contract());
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(retention);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        assertThatThrownBy(() -> retentionService.addRetained(CONTRACT_ID, new BigDecimal("-1")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_BALANCE_NEGATIVE.getCode());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
    }

    @Test
    void reverseRetained_keepsBalanceNonNegative() {
        ErpFinRetentionDO retention = retention("1500", "0", "0");
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(retention);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        ErpFinRetentionDO result = retentionService.reverseRetained(CONTRACT_ID, new BigDecimal("500"));

        assertThat(result.getRetainedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(result.getBalanceAmount()).isEqualByComparingTo("1000.000000");
        verify(retentionMapper).updateById(retention);
    }

    @Test
    void reverseRetained_wouldGoNegative_throws() {
        ErpFinRetentionDO retention = retention("1000", "0", "0");
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(retention);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        assertThatThrownBy(() -> retentionService.reverseRetained(CONTRACT_ID, new BigDecimal("2000")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_BALANCE_NEGATIVE.getCode());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
    }

    @Test
    void getOrCreateRetention_createsLedgerWithZbjNoAndContractRate() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(contract());
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_NO_PREFIX)).thenReturn("ZBJ20261118000001");

        ErpFinRetentionDO retention = retentionService.getOrCreateRetention(CONTRACT_ID);

        InOrder inOrder = inOrder(contractMapper, retentionMapper);
        inOrder.verify(contractMapper).selectByIdForUpdate(CONTRACT_ID);
        inOrder.verify(retentionMapper).selectByContractIdAndType(CONTRACT_ID,
                RetentionTypeEnum.QUALITY.getRetentionType());
        ArgumentCaptor<ErpFinRetentionDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionDO.class);
        inOrder.verify(retentionMapper).insert(captor.capture());
        ErpFinRetentionDO created = captor.getValue();
        assertThat(created.getNo()).isEqualTo("ZBJ20261118000001");
        assertThat(created.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(created.getRetentionType()).isEqualTo(RetentionTypeEnum.QUALITY.getRetentionType());
        assertThat(created.getContractRetentionRate()).isEqualByComparingTo("0.050000");
        assertThat(created.getStatus()).isEqualTo(RetentionStatusEnum.ACCRUING.getStatus());
        assertThat(created.getBalanceAmount()).isEqualByComparingTo("0.000000");
        assertThat(retention).isSameAs(created);
    }

    @Test
    void getOrCreateRetention_existingLedger_returnsWithoutInsert() {
        ErpFinRetentionDO existing = retention("100", "0", "0");
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(contract());
        when(retentionMapper.selectByContractIdAndType(CONTRACT_ID, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(existing);

        ErpFinRetentionDO result = retentionService.getOrCreateRetention(CONTRACT_ID);

        assertThat(result).isSameAs(existing);
        verify(retentionMapper, never()).insert(any(ErpFinRetentionDO.class));
    }

    @Test
    void getOrCreateRetention_contractNotExists_throws() {
        when(contractMapper.selectByIdForUpdate(CONTRACT_ID)).thenReturn(null);

        assertThatThrownBy(() -> retentionService.getOrCreateRetention(CONTRACT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", CONTRACT_NOT_EXISTS.getCode());
        verify(retentionMapper, never()).insert(any(ErpFinRetentionDO.class));
    }

    @Test
    void resolveMonthlyRetentionRate_contractWinsOverHistoricalRate() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(contract());

        assertThat(retentionService.resolveMonthlyRetentionRate(PERIOD_YM, CONTRACT_ID))
                .isEqualByComparingTo("0.050000");
        verify(retentionRateMapper, never()).selectByPeriod(anyString());
    }

    @Test
    void resolveMonthlyRetentionRate_contractWithoutRateFallsBackToHistoricalRate() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .build());
        when(retentionRateMapper.selectByPeriod(PERIOD_YM)).thenReturn(ErpFinRetentionRateDO.builder()
                .periodYm(PERIOD_YM)
                .rate(new BigDecimal("0.03"))
                .status(0)
                .build());

        assertThat(retentionService.resolveMonthlyRetentionRate(PERIOD_YM, CONTRACT_ID))
                .isEqualByComparingTo("0.030000");
    }

    @Test
    void resolveMonthlyRetentionRate_contractMissingAndRateDisabled_returnsZero() {
        when(retentionRateMapper.selectByPeriod(PERIOD_YM)).thenReturn(ErpFinRetentionRateDO.builder()
                .periodYm(PERIOD_YM)
                .rate(new BigDecimal("0.03"))
                .status(20)
                .build());

        assertThat(retentionService.resolveMonthlyRetentionRate(PERIOD_YM, CONTRACT_ID))
                .isEqualByComparingTo("0.000000");
        verify(contractMapper).selectById(CONTRACT_ID);
    }

    // ========== 竣工结算 ==========

    @Test
    void settleRetention_directlyWritesAdjustmentAndSettlesLedger() {
        ErpFinRetentionDO retention = retention("6000", "0", "0");
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        Long id = retentionService.settleRetention(settleReq("100000", "0.05", "多扣退还"));

        assertThat(id).isEqualTo(RETENTION_ID);
        assertThat(retention.getFinalSettlementAmount()).isEqualByComparingTo("100000.000000");
        assertThat(retention.getContractRetentionRate()).isEqualByComparingTo("0.050000");
        assertThat(retention.getTargetAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("-1000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        assertThat(retention.getSettledDate()).isNotNull();
        verify(retentionMapper).updateById(retention);
        verify(retentionAdjustmentMapper, never()).insert(any(ErpFinRetentionAdjustmentDO.class));
        verifyNoInteractions(noRedisDAO);
    }

    @Test
    void settleRetention_defaultRateComesFromContract() {
        ErpFinRetentionDO retention = retention("0", "0", "0");
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .retentionRate(new BigDecimal("0.03"))
                .build());

        Long id = retentionService.settleRetention(settleReq("100000", null, null));

        assertThat(id).isEqualTo(RETENTION_ID);
        assertThat(retention.getContractRetentionRate()).isEqualByComparingTo("0.030000");
        assertThat(retention.getTargetAmount()).isEqualByComparingTo("3000.000000");
        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("3000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("3000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        verify(retentionAdjustmentMapper, never()).insert(any(ErpFinRetentionAdjustmentDO.class));
    }

    @Test
    void settleRetention_repeatedWhenSettledAndUnreleased_recalculates() {
        ErpFinRetentionDO retention = retention("6000", "-1000", "0",
                RetentionStatusEnum.SETTLED.getStatus(), LocalDate.of(2027, 1, 1));
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        Long id = retentionService.settleRetention(settleReq("100000", "0.05", null));

        assertThat(id).isEqualTo(RETENTION_ID);
        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("-1000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
    }

    @Test
    void settleRetention_releasedAmountNotZero_throws() {
        ErpFinRetentionDO retention = retention("5000", "0", "1000");
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        assertThatThrownBy(() -> retentionService.settleRetention(settleReq("100000", "0.05", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_SETTLE_FAIL_RELEASED.getCode());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
    }

    @Test
    void settleRetention_invalidRate_throws() {
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.settleRetention(settleReq("100000", "1.2", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RATE_INVALID.getCode());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
    }

    @Test
    void settleRetention_finalAmountNotPositive_throws() {
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));

        assertThatThrownBy(() -> retentionService.settleRetention(settleReq("0", "0.05", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_SETTLE_AMOUNT_INVALID.getCode());
    }

    // ========== 质保金释放 ==========

    @Test
    void quickReleaseRetention_full_createsApprovedReleaseAndReceivable() {
        ErpFinRetentionDO retention = settledRetention("5000", "0", "0");
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX)).thenReturn(RELEASE_NO);
        when(retentionReleaseMapper.insert(any(ErpFinRetentionReleaseDO.class)))
                .thenAnswer(invocation -> {
                    ErpFinRetentionReleaseDO entity = invocation.getArgument(0);
                    entity.setId(RELEASE_ID);
                    return 1;
                });
        when(receivableService.calculateDueDate(RELEASE_DATE, CONTRACT_ID)).thenReturn(DUE_DATE);
        when(receivableService.createAutoReceivable(eq(ReceivableSourceTypeEnum.RETAINAGE), eq(RELEASE_ID),
                eq(RELEASE_NO), eq(PROJECT_ID), eq(CONTRACT_ID), eq(RELEASE_DATE), any(BigDecimal.class),
                isNull(), eq(DUE_DATE), eq(DueDateSourceEnum.TERMS), anyString()))
                .thenReturn(receivable(RECEIVABLE_ID, "5000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));

        Long releaseId = retentionService.quickReleaseRetention(
                quickReleaseReq(null, "质保期满释放"));

        assertThat(releaseId).isEqualTo(RELEASE_ID);
        ArgumentCaptor<ErpFinRetentionReleaseDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionReleaseDO.class);
        verify(retentionReleaseMapper).insert(captor.capture());
        ErpFinRetentionReleaseDO release = captor.getValue();
        assertThat(release.getReleaseType()).isEqualTo(RetentionReleaseTypeEnum.FULL.getReleaseType());
        assertThat(release.getAmount()).isEqualByComparingTo("5000.000000");
        assertThat(release.getStatus()).isEqualTo(RetentionDocStatusEnum.APPROVED.getStatus());
        assertThat(release.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("0.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.RELEASED.getStatus());
        verify(retentionReleaseMapper).updateById(release);
        verify(documentEventService).record(DocumentBizTypeConstants.RETENTION_RELEASE, RELEASE_ID,
                "QUICK_RELEASE", null, RetentionDocStatusEnum.APPROVED.getStatus(),
                null, "质保期满释放", null);
    }

    @Test
    void quickReleaseRetention_partial_keepsLedgerSettled() {
        ErpFinRetentionDO retention = settledRetention("5000", "0", "0");
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX)).thenReturn(RELEASE_NO);
        when(retentionReleaseMapper.insert(any(ErpFinRetentionReleaseDO.class)))
                .thenAnswer(invocation -> {
                    ErpFinRetentionReleaseDO entity = invocation.getArgument(0);
                    entity.setId(RELEASE_ID);
                    return 1;
                });
        when(receivableService.calculateDueDate(RELEASE_DATE, CONTRACT_ID)).thenReturn(DUE_DATE);
        when(receivableService.createAutoReceivable(any(), eq(RELEASE_ID), eq(RELEASE_NO), eq(PROJECT_ID),
                eq(CONTRACT_ID), eq(RELEASE_DATE), any(BigDecimal.class), isNull(), eq(DUE_DATE),
                eq(DueDateSourceEnum.TERMS), anyString()))
                .thenReturn(receivable(RECEIVABLE_ID, "2000", "0",
                        ReceivableStatusEnum.PENDING.getStatus()));

        retentionService.quickReleaseRetention(quickReleaseReq("2000", null));

        ArgumentCaptor<ErpFinRetentionReleaseDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionReleaseDO.class);
        verify(retentionReleaseMapper).insert(captor.capture());
        assertThat(captor.getValue().getReleaseType())
                .isEqualTo(RetentionReleaseTypeEnum.PARTIAL.getReleaseType());
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("2000.000000");
        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("2000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("3000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
    }

    @Test
    void quickReleaseRetention_notSettled_throws() {
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));

        assertThatThrownBy(() -> retentionService.quickReleaseRetention(
                quickReleaseReq("2000", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_NOT_SETTLED.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void quickReleaseRetention_settlementAdjustmentPending_throws() {
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID))
                .thenReturn(settledRetention("5000", "0", "0"));
        when(retentionAdjustmentMapper.selectCountByRetentionIdAndTypeAndStatus(RETENTION_ID,
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(),
                RetentionDocStatusEnum.DRAFT.getStatus())).thenReturn(1L);

        assertThatThrownBy(() -> retentionService.quickReleaseRetention(
                quickReleaseReq("2000", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void quickReleaseRetention_amountExceedsBalance_throws() {
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID))
                .thenReturn(settledRetention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.quickReleaseRetention(
                quickReleaseReq("1000.000001", null)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_EXCEED_BALANCE.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void createRetentionRelease_partialValid_savesFromLedger() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("5000", "0", "0"));
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX)).thenReturn(RELEASE_NO);
        when(retentionReleaseMapper.insert(any(ErpFinRetentionReleaseDO.class)))
                .thenAnswer(invocation -> {
                    ErpFinRetentionReleaseDO entity = invocation.getArgument(0);
                    entity.setId(RELEASE_ID);
                    return 1;
                });

        Long id = retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000"));

        assertThat(id).isEqualTo(RELEASE_ID);
        ArgumentCaptor<ErpFinRetentionReleaseDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionReleaseDO.class);
        verify(retentionReleaseMapper).insert(captor.capture());
        ErpFinRetentionReleaseDO created = captor.getValue();
        assertThat(created.getNo()).isEqualTo(RELEASE_NO);
        assertThat(created.getRetentionId()).isEqualTo(RETENTION_ID);
        assertThat(created.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(created.getContractId()).isEqualTo(CONTRACT_ID);
        assertThat(created.getReleaseDate()).isEqualTo(RELEASE_DATE);
        assertThat(created.getReleaseType()).isEqualTo(RetentionReleaseTypeEnum.PARTIAL.getReleaseType());
        assertThat(created.getAmount()).isEqualByComparingTo("2000.000000");
        assertThat(created.getStatus()).isEqualTo(RetentionDocStatusEnum.DRAFT.getStatus());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_RELEASE), eq(RELEASE_ID),
                eq("CREATE"), isNull(), eq(RetentionDocStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void createRetentionRelease_fullAmountMatchesBalance_saves() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("1000", "0", "0"));
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_RELEASE_NO_PREFIX)).thenReturn(RELEASE_NO);

        retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.FULL.getReleaseType(), "1000"));

        verify(retentionReleaseMapper).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void createRetentionRelease_partialExceedBalance_throws() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "1000.000001")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_EXCEED_BALANCE.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void createRetentionRelease_fullAmountMismatch_throws() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.FULL.getReleaseType(), "900")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FULL_AMOUNT_INVALID.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void createRetentionRelease_invalidTypeOrAmount_throws() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.createRetentionRelease(releaseReq("WHATEVER", "100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_TYPE_INVALID.getCode());
        assertThatThrownBy(() -> retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "0")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_AMOUNT_INVALID.getCode());
    }

    @Test
    void createRetentionRelease_notSettled_throws() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));

        assertThatThrownBy(() -> retentionService.createRetentionRelease(
                releaseReq(RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_NOT_SETTLED.getCode());
        verify(retentionReleaseMapper, never()).insert(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void updateRetentionRelease_notSettled_throws() {
        ErpFinRetentionReleaseDO draft = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(draft);
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));
        RetentionReleaseSaveReqVO updateReq = releaseReq(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "1500");
        updateReq.setId(RELEASE_ID);

        assertThatThrownBy(() -> retentionService.updateRetentionRelease(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_NOT_SETTLED.getCode());
        verify(retentionReleaseMapper, never()).updateById(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void updateRetentionRelease_settlementAdjustmentPending_throws() {
        ErpFinRetentionReleaseDO draft = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(draft);
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("6000", "0", "0"));
        when(retentionAdjustmentMapper.selectCountByRetentionIdAndTypeAndStatus(RETENTION_ID,
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(),
                RetentionDocStatusEnum.DRAFT.getStatus())).thenReturn(1L);
        RetentionReleaseSaveReqVO updateReq = releaseReq(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "1500");
        updateReq.setId(RELEASE_ID);

        assertThatThrownBy(() -> retentionService.updateRetentionRelease(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING.getCode());
        verify(retentionReleaseMapper, never()).updateById(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void approveRetentionRelease_generatesRetainageReceivable() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = settledRetention("5000", "0", "0");
        ErpFinReceivableDO receivable = receivable(RECEIVABLE_ID, "2000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);
        when(receivableService.calculateDueDate(RELEASE_DATE, CONTRACT_ID)).thenReturn(DUE_DATE);
        when(receivableService.createAutoReceivable(eq(ReceivableSourceTypeEnum.RETAINAGE), eq(RELEASE_ID),
                eq(RELEASE_NO), eq(PROJECT_ID), eq(CONTRACT_ID), eq(RELEASE_DATE), any(BigDecimal.class),
                isNull(), eq(DUE_DATE), eq(DueDateSourceEnum.TERMS), anyString())).thenReturn(receivable);

        retentionService.approveRetentionRelease(RELEASE_ID);

        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("2000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("3000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        assertThat(release.getReceivableId()).isEqualTo(RECEIVABLE_ID);
        assertThat(release.getStatus()).isEqualTo(RetentionDocStatusEnum.APPROVED.getStatus());
        assertThat(release.getApproveTime()).isNotNull();
        ArgumentCaptor<BigDecimal> amountCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(receivableService).createAutoReceivable(eq(ReceivableSourceTypeEnum.RETAINAGE), eq(RELEASE_ID),
                eq(RELEASE_NO), eq(PROJECT_ID), eq(CONTRACT_ID), eq(RELEASE_DATE), amountCaptor.capture(),
                isNull(), eq(DUE_DATE), eq(DueDateSourceEnum.TERMS), anyString());
        assertThat(amountCaptor.getValue()).isEqualByComparingTo("2000.000000");
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_RELEASE), eq(RELEASE_ID),
                eq("APPROVE"), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                eq(RetentionDocStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void approveRetentionRelease_fullZeroesBalance_marksReleased() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.FULL.getReleaseType(), "5000", RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = settledRetention("5000", "0", "0");
        ErpFinReceivableDO receivable = receivable(RECEIVABLE_ID, "5000", "0",
                ReceivableStatusEnum.PENDING.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);
        when(receivableService.calculateDueDate(RELEASE_DATE, CONTRACT_ID)).thenReturn(DUE_DATE);
        when(receivableService.createAutoReceivable(any(), eq(RELEASE_ID), eq(RELEASE_NO), eq(PROJECT_ID),
                eq(CONTRACT_ID), eq(RELEASE_DATE), any(BigDecimal.class), isNull(), eq(DUE_DATE),
                eq(DueDateSourceEnum.TERMS), anyString())).thenReturn(receivable);

        retentionService.approveRetentionRelease(RELEASE_ID);

        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("0.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.RELEASED.getStatus());
    }

    @Test
    void approveRetentionRelease_repeatApprove_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        release.setReceivableId(RECEIVABLE_ID);
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);

        assertThatThrownBy(() -> retentionService.approveRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_RECEIVABLE_EXISTS.getCode());
        verify(retentionMapper, never()).selectByIdForUpdate(anyLong());
    }

    @Test
    void approveRetentionRelease_amountExceedsBalance_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(settledRetention("1000", "0", "0"));

        assertThatThrownBy(() -> retentionService.approveRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_EXCEED_BALANCE.getCode());
        verify(receivableService, never()).createAutoReceivable(any(), anyLong(), anyString(), anyLong(),
                anyLong(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void approveRetentionRelease_notSettled_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));

        assertThatThrownBy(() -> retentionService.approveRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_NOT_SETTLED.getCode());
        verify(receivableService, never()).createAutoReceivable(any(), anyLong(), anyString(), anyLong(),
                anyLong(), any(), any(), any(), any(), any(), any());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
    }

    @Test
    void approveRetentionRelease_settlementAdjustmentPending_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(settledRetention("6000", "0", "0"));
        when(retentionAdjustmentMapper.selectCountByRetentionIdAndTypeAndStatus(RETENTION_ID,
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(),
                RetentionDocStatusEnum.DRAFT.getStatus())).thenReturn(1L);

        assertThatThrownBy(() -> retentionService.approveRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_FAIL_SETTLEMENT_PENDING.getCode());
        verifyNoInteractions(receivableService);
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
        verify(retentionReleaseMapper, never()).updateById(any(ErpFinRetentionReleaseDO.class));
    }

    @Test
    void voidRetentionRelease_reversesReleasedAndRestoresSettledStatus() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        release.setReceivableId(RECEIVABLE_ID);
        ErpFinRetentionDO retention = retention("5000", "0", "2000",
                RetentionStatusEnum.RELEASED.getStatus(), LocalDate.of(2027, 1, 1));
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(receivableService.getReceivableBySource(ReceivableSourceTypeEnum.RETAINAGE.getSourceType(),
                RELEASE_ID)).thenReturn(receivable(RECEIVABLE_ID, "2000", "0",
                ReceivableStatusEnum.PENDING.getStatus()));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.voidRetentionRelease(RELEASE_ID);

        verify(receivableService).voidAutoReceivableBySource(
                ReceivableSourceTypeEnum.RETAINAGE.getSourceType(), RELEASE_ID);
        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("0.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        assertThat(release.getStatus()).isEqualTo(RetentionDocStatusEnum.VOID.getStatus());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_RELEASE), eq(RELEASE_ID),
                eq("VOID"), eq(RetentionDocStatusEnum.APPROVED.getStatus()),
                eq(RetentionDocStatusEnum.VOID.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void voidRetentionRelease_notSettled_restoresAccruingStatus() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        release.setReceivableId(RECEIVABLE_ID);
        ErpFinRetentionDO retention = retention("5000", "0", "2000",
                RetentionStatusEnum.RELEASED.getStatus(), null);
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(receivableService.getReceivableBySource(ReceivableSourceTypeEnum.RETAINAGE.getSourceType(),
                RELEASE_ID)).thenReturn(receivable(RECEIVABLE_ID, "2000", "0",
                ReceivableStatusEnum.PENDING.getStatus()));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.voidRetentionRelease(RELEASE_ID);

        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.ACCRUING.getStatus());
    }

    @Test
    void returnRetentionRelease_revertsToDraftAndReversesReceivable() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        release.setReceivableId(RECEIVABLE_ID);
        ErpFinRetentionDO retention = retention("5000", "0", "2000",
                RetentionStatusEnum.RELEASED.getStatus(), LocalDate.of(2027, 1, 1));
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(receivableService.getReceivableBySource(ReceivableSourceTypeEnum.RETAINAGE.getSourceType(),
                RELEASE_ID)).thenReturn(receivable(RECEIVABLE_ID, "2000", "0",
                ReceivableStatusEnum.PENDING.getStatus()));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(0L);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.returnRetentionRelease(RELEASE_ID);

        verify(receivableService).voidAutoReceivableBySource(
                ReceivableSourceTypeEnum.RETAINAGE.getSourceType(), RELEASE_ID);
        assertThat(retention.getReleasedAmount()).isEqualByComparingTo("0.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("5000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        verify(retentionReleaseMapper).update(isNull(), any());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_RELEASE), eq(RELEASE_ID),
                eq("RETURN"), eq(RetentionDocStatusEnum.APPROVED.getStatus()),
                eq(RetentionDocStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void voidRetentionRelease_receivedReceivable_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(receivableService.getReceivableBySource(ReceivableSourceTypeEnum.RETAINAGE.getSourceType(),
                RELEASE_ID)).thenReturn(receivable(RECEIVABLE_ID, "2000", "500",
                ReceivableStatusEnum.PARTIAL.getStatus()));

        assertThatThrownBy(() -> retentionService.voidRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_VOID_FAIL_RECEIVED.getCode());
        verify(receivableService, never()).voidAutoReceivableBySource(anyString(), anyLong());
        verify(retentionMapper, never()).selectByIdForUpdate(anyLong());
    }

    @Test
    void voidRetentionRelease_receivableHasAllocation_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);
        when(receivableService.getReceivableBySource(ReceivableSourceTypeEnum.RETAINAGE.getSourceType(),
                RELEASE_ID)).thenReturn(receivable(RECEIVABLE_ID, "2000", "0",
                ReceivableStatusEnum.PENDING.getStatus()));
        when(receiptAllocationMapper.selectCountActiveByReceivableId(RECEIVABLE_ID)).thenReturn(1L);

        assertThatThrownBy(() -> retentionService.voidRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_VOID_FAIL_RECEIVED.getCode());
        verify(receivableService, never()).voidAutoReceivableBySource(anyString(), anyLong());
    }

    @Test
    void voidRetentionRelease_draftStatus_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(release);

        assertThatThrownBy(() -> retentionService.voidRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_STATUS_INVALID.getCode());
    }

    @Test
    void getRetentionRelease_ownershipMismatch_throws() {
        ErpFinRetentionReleaseDO release = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        release.setProjectId(999L);
        when(retentionReleaseMapper.selectById(RELEASE_ID)).thenReturn(release);
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));

        assertThatThrownBy(() -> retentionService.getRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_NOT_EXISTS.getCode());
    }

    // ========== 质保金调整 ==========

    @Test
    void createRetentionAdjustment_manualValid_savesFromLedger() {
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));
        when(noRedisDAO.generate(ErpNoRedisDAO.RETENTION_ADJUSTMENT_NO_PREFIX)).thenReturn(ADJUSTMENT_NO);
        when(retentionAdjustmentMapper.insert(any(ErpFinRetentionAdjustmentDO.class)))
                .thenAnswer(invocation -> {
                    ErpFinRetentionAdjustmentDO entity = invocation.getArgument(0);
                    entity.setId(ADJUSTMENT_ID);
                    return 1;
                });

        Long id = retentionService.createRetentionAdjustment(adjustmentReq(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "-1000", "退还多扣"));

        assertThat(id).isEqualTo(ADJUSTMENT_ID);
        ArgumentCaptor<ErpFinRetentionAdjustmentDO> captor =
                ArgumentCaptor.forClass(ErpFinRetentionAdjustmentDO.class);
        verify(retentionAdjustmentMapper).insert(captor.capture());
        ErpFinRetentionAdjustmentDO created = captor.getValue();
        assertThat(created.getNo()).isEqualTo(ADJUSTMENT_NO);
        assertThat(created.getRetentionId()).isEqualTo(RETENTION_ID);
        assertThat(created.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(created.getContractId()).isEqualTo(CONTRACT_ID);
        assertThat(created.getAdjustmentType())
                .isEqualTo(RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType());
        assertThat(created.getAdjustmentDate()).isEqualTo(RELEASE_DATE);
        assertThat(created.getAmount()).isEqualByComparingTo("-1000.000000");
        assertThat(created.getReason()).isEqualTo("退还多扣");
        assertThat(created.getStatus()).isEqualTo(RetentionDocStatusEnum.DRAFT.getStatus());
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_ADJUSTMENT),
                eq(ADJUSTMENT_ID), eq("CREATE"), isNull(), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull());
    }

    @Test
    void createRetentionAdjustment_manualSettlementType_throws() {
        assertThatThrownBy(() -> retentionService.createRetentionAdjustment(adjustmentReq(
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(), "1000", "手工结算")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_TYPE_INVALID.getCode());
        verify(retentionAdjustmentMapper, never()).insert(any(ErpFinRetentionAdjustmentDO.class));
    }

    @Test
    void createRetentionAdjustment_invalidFields_throws() {
        assertThatThrownBy(() -> retentionService.createRetentionAdjustment(adjustmentReq(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "0", "原因")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_AMOUNT_INVALID.getCode());
        assertThatThrownBy(() -> retentionService.createRetentionAdjustment(adjustmentReq(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000", "  ")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_REASON_REQUIRED.getCode());
    }

    @Test
    void approveRetentionAdjustment_positiveIncreasesAdjustedAndBalance() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("5000", "0", "0");
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.approveRetentionAdjustment(ADJUSTMENT_ID);

        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("6000.000000");
        assertThat(adjustment.getStatus()).isEqualTo(RetentionDocStatusEnum.APPROVED.getStatus());
        assertThat(adjustment.getApproveTime()).isNotNull();
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_ADJUSTMENT),
                eq(ADJUSTMENT_ID), eq("APPROVE"), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                eq(RetentionDocStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void approveRetentionAdjustment_negativeKeepsBalanceNonNegative() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "-2000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("5000", "0", "0");
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.approveRetentionAdjustment(ADJUSTMENT_ID);

        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("-2000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("3000.000000");
        assertThat(adjustment.getStatus()).isEqualTo(RetentionDocStatusEnum.APPROVED.getStatus());
    }

    @Test
    void approveRetentionAdjustment_settlementDraftAppliesAndKeepsSettled() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(), "-1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("6000", "500", "0",
                RetentionStatusEnum.SETTLED.getStatus(), LocalDate.of(2027, 1, 1));
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.approveRetentionAdjustment(ADJUSTMENT_ID);

        // 有符号累计：500 + (-1000) = -500；余额 = 6000 - 500 - 0 = 5500
        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("-500.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("5500.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
        assertThat(adjustment.getStatus()).isEqualTo(RetentionDocStatusEnum.APPROVED.getStatus());
        assertThat(adjustment.getApproveTime()).isNotNull();
        verify(retentionMapper).updateById(retention);
        verify(retentionAdjustmentMapper).updateById(adjustment);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_ADJUSTMENT),
                eq(ADJUSTMENT_ID), eq("APPROVE"), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                eq(RetentionDocStatusEnum.APPROVED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void approveRetentionAdjustment_negativeWouldGoNegative_throws() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "-6000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("5000", "0", "0");
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        assertThatThrownBy(() -> retentionService.approveRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_BALANCE_NEGATIVE.getCode());
        verify(retentionMapper, never()).updateById(any(ErpFinRetentionDO.class));
        verify(retentionAdjustmentMapper, never()).updateById(any(ErpFinRetentionAdjustmentDO.class));
    }

    @Test
    void approveRetentionAdjustment_releasedLedgerPositiveAdjustment_restoresSettled() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("5000", "0", "5000",
                RetentionStatusEnum.RELEASED.getStatus(), LocalDate.of(2027, 1, 1));
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.approveRetentionAdjustment(ADJUSTMENT_ID);

        assertThat(retention.getAdjustedAmount()).isEqualByComparingTo("1000.000000");
        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("1000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.SETTLED.getStatus());
    }

    @Test
    void approveRetentionAdjustment_notSettled_staysAccruing() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        ErpFinRetentionDO retention = retention("5000", "0", "0");
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);
        when(retentionMapper.selectByIdForUpdate(RETENTION_ID)).thenReturn(retention);

        retentionService.approveRetentionAdjustment(ADJUSTMENT_ID);

        assertThat(retention.getBalanceAmount()).isEqualByComparingTo("6000.000000");
        assertThat(retention.getStatus()).isEqualTo(RetentionStatusEnum.ACCRUING.getStatus());
    }

    @Test
    void approveRetentionAdjustment_alreadyApproved_throws() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);

        assertThatThrownBy(() -> retentionService.approveRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_STATUS_INVALID.getCode());
    }

    @Test
    void voidRetentionAdjustment_approvedNotVoidable_throws() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);

        assertThatThrownBy(() -> retentionService.voidRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_APPROVED_NOT_VOIDABLE.getCode());
        verify(retentionAdjustmentMapper, never()).updateById(any(ErpFinRetentionAdjustmentDO.class));
    }

    @Test
    void voidRetentionAdjustment_draftDeletes() {
        ErpFinRetentionAdjustmentDO adjustment = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(adjustment);

        retentionService.voidRetentionAdjustment(ADJUSTMENT_ID);

        verify(retentionAdjustmentMapper).deleteById(ADJUSTMENT_ID);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_ADJUSTMENT),
                eq(ADJUSTMENT_ID), eq("DELETE"), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void updateAndDeleteRetentionRelease_nonDraft_throws() {
        ErpFinRetentionReleaseDO approved = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(approved);
        RetentionReleaseSaveReqVO updateReq = releaseReq(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000");
        updateReq.setId(RELEASE_ID);

        assertThatThrownBy(() -> retentionService.updateRetentionRelease(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_STATUS_INVALID.getCode());
        assertThatThrownBy(() -> retentionService.deleteRetentionRelease(RELEASE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_RELEASE_STATUS_INVALID.getCode());
        verify(retentionReleaseMapper, never()).updateById(any(ErpFinRetentionReleaseDO.class));
        verify(retentionReleaseMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateRetentionRelease_draft_revalidatesAndSaves() {
        ErpFinRetentionReleaseDO draft = release(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "2000", RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionReleaseMapper.selectByIdForUpdate(RELEASE_ID)).thenReturn(draft);
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(settledRetention("5000", "0", "0"));
        RetentionReleaseSaveReqVO updateReq = releaseReq(
                RetentionReleaseTypeEnum.PARTIAL.getReleaseType(), "1500");
        updateReq.setId(RELEASE_ID);

        retentionService.updateRetentionRelease(updateReq);

        assertThat(draft.getAmount()).isEqualByComparingTo("1500.000000");
        verify(retentionReleaseMapper).updateById(draft);
        verify(documentEventService).record(eq(DocumentBizTypeConstants.RETENTION_RELEASE), eq(RELEASE_ID),
                eq("UPDATE"), eq(RetentionDocStatusEnum.DRAFT.getStatus()),
                eq(RetentionDocStatusEnum.DRAFT.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void updateAndDeleteRetentionAdjustment_nonDraft_throws() {
        ErpFinRetentionAdjustmentDO approved = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.APPROVED.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(approved);
        RetentionAdjustmentSaveReqVO updateReq = adjustmentReq(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000", "原因");
        updateReq.setId(ADJUSTMENT_ID);

        assertThatThrownBy(() -> retentionService.updateRetentionAdjustment(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_STATUS_INVALID.getCode());
        assertThatThrownBy(() -> retentionService.deleteRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_ADJUSTMENT_STATUS_INVALID.getCode());
        verify(retentionAdjustmentMapper, never()).updateById(any(ErpFinRetentionAdjustmentDO.class));
        verify(retentionAdjustmentMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateAndDeleteRetentionAdjustment_settlementDraftLocked_throws() {
        ErpFinRetentionAdjustmentDO settlement = adjustment(
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(settlement);
        RetentionAdjustmentSaveReqVO updateReq = adjustmentReq(
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(), "1000", "原因");
        updateReq.setId(ADJUSTMENT_ID);

        assertThatThrownBy(() -> retentionService.updateRetentionAdjustment(updateReq))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED.getCode());
        assertThatThrownBy(() -> retentionService.deleteRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED.getCode());
        verify(retentionAdjustmentMapper, never()).updateById(any(ErpFinRetentionAdjustmentDO.class));
        verify(retentionAdjustmentMapper, never()).deleteById(anyLong());
    }

    @Test
    void voidRetentionAdjustment_settlementDraftLocked_throws() {
        ErpFinRetentionAdjustmentDO settlement = adjustment(
                RetentionAdjustmentTypeEnum.SETTLEMENT.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(settlement);

        assertThatThrownBy(() -> retentionService.voidRetentionAdjustment(ADJUSTMENT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", RETENTION_SETTLEMENT_ADJUSTMENT_LOCKED.getCode());
        verify(retentionAdjustmentMapper, never()).updateById(any(ErpFinRetentionAdjustmentDO.class));
    }

    @Test
    void updateRetentionAdjustment_manualDraft_updates() {
        ErpFinRetentionAdjustmentDO draft = adjustment(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1000",
                RetentionDocStatusEnum.DRAFT.getStatus());
        when(retentionAdjustmentMapper.selectByIdForUpdate(ADJUSTMENT_ID)).thenReturn(draft);
        when(retentionMapper.selectById(RETENTION_ID)).thenReturn(retention("5000", "0", "0"));
        RetentionAdjustmentSaveReqVO updateReq = adjustmentReq(
                RetentionAdjustmentTypeEnum.MANUAL.getAdjustmentType(), "1500", "修正");
        updateReq.setId(ADJUSTMENT_ID);

        retentionService.updateRetentionAdjustment(updateReq);

        assertThat(draft.getAmount()).isEqualByComparingTo("1500.000000");
        verify(retentionAdjustmentMapper).updateById(draft);
    }

    private static RetentionRateSaveReqVO rateReq(String periodYm, String rate, Integer status, String remark) {
        RetentionRateSaveReqVO reqVO = new RetentionRateSaveReqVO();
        reqVO.setPeriodYm(periodYm);
        reqVO.setRate(new BigDecimal(rate));
        reqVO.setStatus(status);
        reqVO.setRemark(remark);
        return reqVO;
    }

    private static ErpContractDO contract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .retentionRate(new BigDecimal("0.05"))
                .build();
    }

    private static ErpFinRetentionDO retention(String retained, String adjusted, String released) {
        return retention(retained, adjusted, released, RetentionStatusEnum.ACCRUING.getStatus(), null);
    }

    /**
     * 已竣工结算的台账：释放类用例的前置条件（先结算后释放）
     */
    private static ErpFinRetentionDO settledRetention(String retained, String adjusted, String released) {
        return retention(retained, adjusted, released, RetentionStatusEnum.SETTLED.getStatus(),
                LocalDate.of(2027, 1, 1));
    }

    private static ErpFinRetentionDO retention(String retained, String adjusted, String released,
                                                     Integer status, LocalDate settledDate) {
        BigDecimal retainedAmount = new BigDecimal(retained);
        BigDecimal adjustedAmount = new BigDecimal(adjusted);
        BigDecimal releasedAmount = new BigDecimal(released);
        return ErpFinRetentionDO.builder()
                .id(RETENTION_ID)
                .no("ZBJ20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .retentionType(RetentionTypeEnum.QUALITY.getRetentionType())
                .retainedAmount(retainedAmount)
                .adjustedAmount(adjustedAmount)
                .releasedAmount(releasedAmount)
                .balanceAmount(retainedAmount.add(adjustedAmount).subtract(releasedAmount))
                .status(status)
                .settledDate(settledDate)
                .build();
    }

    private static ErpFinRetentionReleaseDO release(String releaseType, String amount, Integer status) {
        return ErpFinRetentionReleaseDO.builder()
                .id(RELEASE_ID)
                .no(RELEASE_NO)
                .retentionId(RETENTION_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .releaseDate(RELEASE_DATE)
                .releaseType(releaseType)
                .amount(new BigDecimal(amount))
                .status(status)
                .build();
    }

    private static ErpFinRetentionAdjustmentDO adjustment(String adjustmentType, String amount,
                                                                Integer status) {
        return ErpFinRetentionAdjustmentDO.builder()
                .id(ADJUSTMENT_ID)
                .no(ADJUSTMENT_NO)
                .retentionId(RETENTION_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .adjustmentType(adjustmentType)
                .adjustmentDate(RELEASE_DATE)
                .amount(new BigDecimal(amount))
                .reason("调整原因")
                .status(status)
                .build();
    }

    private static ErpFinReceivableDO receivable(Long id, String amount, String receivedAmount,
                                                       Integer status) {
        BigDecimal total = new BigDecimal(amount);
        BigDecimal received = new BigDecimal(receivedAmount);
        return ErpFinReceivableDO.builder()
                .id(id)
                .no("YS20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .sourceType(ReceivableSourceTypeEnum.RETAINAGE.getSourceType())
                .sourceId(RELEASE_ID)
                .amount(total)
                .receivedAmount(received)
                .unreceivedAmount(total.subtract(received))
                .status(status)
                .build();
    }

    private static RetentionReleaseSaveReqVO releaseReq(String releaseType, String amount) {
        RetentionReleaseSaveReqVO reqVO = new RetentionReleaseSaveReqVO();
        reqVO.setRetentionId(RETENTION_ID);
        reqVO.setReleaseDate(RELEASE_DATE);
        reqVO.setReleaseType(releaseType);
        reqVO.setAmount(new BigDecimal(amount));
        return reqVO;
    }

    private static RetentionQuickReleaseReqVO quickReleaseReq(String amount, String remark) {
        RetentionQuickReleaseReqVO reqVO = new RetentionQuickReleaseReqVO();
        reqVO.setRetentionId(RETENTION_ID);
        reqVO.setAmount(amount != null ? new BigDecimal(amount) : null);
        reqVO.setReleaseDate(RELEASE_DATE);
        reqVO.setRemark(remark);
        return reqVO;
    }

    private static RetentionAdjustmentSaveReqVO adjustmentReq(String adjustmentType, String amount, String reason) {
        RetentionAdjustmentSaveReqVO reqVO = new RetentionAdjustmentSaveReqVO();
        reqVO.setRetentionId(RETENTION_ID);
        reqVO.setAdjustmentType(adjustmentType);
        reqVO.setAdjustmentDate(RELEASE_DATE);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setReason(reason);
        return reqVO;
    }

    private static RetentionSettleReqVO settleReq(String finalSettlementAmount, String rate, String reason) {
        RetentionSettleReqVO reqVO = new RetentionSettleReqVO();
        reqVO.setRetentionId(RETENTION_ID);
        reqVO.setFinalSettlementAmount(new BigDecimal(finalSettlementAmount));
        reqVO.setContractRetentionRate(rate != null ? new BigDecimal(rate) : null);
        reqVO.setReason(reason);
        return reqVO;
    }

}
