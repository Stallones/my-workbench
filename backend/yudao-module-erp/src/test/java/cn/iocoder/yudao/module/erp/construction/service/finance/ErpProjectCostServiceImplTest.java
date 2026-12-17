package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.DocumentNoResolver;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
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
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_COST_SOURCE_VERSION_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpProjectCostServiceImpl} 的单元测试
 *
 * 覆盖：成本版本化双路径、负向原分录、对称反冲与付款失败重发重新激活。
 */
@ExtendWith(MockitoExtension.class)
class ErpProjectCostServiceImplTest {

    private static final Long PROJECT_ID = 2L;
    private static final Long PAYMENT_ID = 800L;
    private static final Long ITEM_ID = 9L;
    private static final LocalDate BIZ_DATE = LocalDate.of(2026, 11, 18);

    @Mock
    private ErpProjectCostMapper projectCostMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpCostCodeService costCodeService;
    @Mock
    private DocumentNoResolver documentNoResolver;

    @InjectMocks
    private ErpProjectCostServiceImpl projectCostService;

    // ==================== addCost ====================

    @Test
    void addCost_defaultsPostingVersionZero() {
        ProjectCostSaveReqVO reqVO = buildCostReqVO(DocumentBizTypeConstants.PAYROLL, 10L,
                new BigDecimal("100"), null);
        when(projectCostMapper.selectOriginByKey(DocumentBizTypeConstants.PAYROLL, 10L, 0L, 0L,
                PROJECT_ID, 0)).thenReturn(null);

        projectCostService.addCost(reqVO);

        ArgumentCaptor<ErpProjectCostDO> captor = ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper).insert(captor.capture());
        ErpProjectCostDO cost = captor.getValue();
        assertThat(cost.getDirection()).isEqualTo(1);
        assertThat(cost.getReversalOf()).isNull();
        assertThat(cost.getPostingVersion()).isZero();
        assertThat(cost.getAmount()).isEqualByComparingTo("100.000000");
        assertThat(cost.getBusinessDate()).isEqualTo(BIZ_DATE);
    }

    @Test
    void addCost_withExplicitVersion_isIdempotentOnSixKeys() {
        ProjectCostSaveReqVO reqVO = buildCostReqVO(DocumentBizTypeConstants.PURCHASE_IN, 20L,
                new BigDecimal("1000"), 3);
        ErpProjectCostDO exists = ErpProjectCostDO.builder().id(77L).build();
        when(projectCostMapper.selectOriginByKey(DocumentBizTypeConstants.PURCHASE_IN, 20L, 0L, 0L,
                PROJECT_ID, 3)).thenReturn(exists);

        assertThat(projectCostService.addCost(reqVO)).isEqualTo(77L);
        verify(projectCostMapper, never()).insert(any(ErpProjectCostDO.class));
    }

    @Test
    void addCost_nonPositiveAmount_throws() {
        ProjectCostSaveReqVO reqVO = buildCostReqVO(DocumentBizTypeConstants.PAYROLL, 10L,
                BigDecimal.ZERO, null);

        assertThatThrownBy(() -> projectCostService.addCost(reqVO))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getCode())
                .isEqualTo(PROJECT_COST_AMOUNT_INVALID.getCode());
        verify(projectCostMapper, never()).insert(any(ErpProjectCostDO.class));
    }

    // ==================== addOffsetCost ====================

    @Test
    void addOffsetCost_positiveInput_persistsNegativeOriginalEntry() {
        ProjectCostOffsetSaveReqVO reqVO = new ProjectCostOffsetSaveReqVO();
        fill(reqVO, DocumentBizTypeConstants.PURCHASE_RETURN, 55L,
                new BigDecimal("400"), 1);
        when(projectCostMapper.selectOriginByKey(DocumentBizTypeConstants.PURCHASE_RETURN, 55L, 0L,
                0L, PROJECT_ID, 1)).thenReturn(null);

        projectCostService.addOffsetCost(reqVO);

        ArgumentCaptor<ErpProjectCostDO> captor = ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper).insert(captor.capture());
        ErpProjectCostDO cost = captor.getValue();
        assertThat(cost.getAmount()).isEqualByComparingTo("-400.000000");
        assertThat(cost.getDirection()).isEqualTo(-1);
        assertThat(cost.getReversalOf()).isNull();
        assertThat(cost.getPostingVersion()).isEqualTo(1);
    }

    @Test
    void addOffsetCost_existingNegativeOrigin_returnsExistingId() {
        ProjectCostOffsetSaveReqVO reqVO = new ProjectCostOffsetSaveReqVO();
        fill(reqVO, DocumentBizTypeConstants.PURCHASE_RETURN, 55L,
                new BigDecimal("400"), 1);
        ErpProjectCostDO exists = ErpProjectCostDO.builder().id(88L).build();
        when(projectCostMapper.selectOriginByKey(DocumentBizTypeConstants.PURCHASE_RETURN, 55L, 0L,
                0L, PROJECT_ID, 1)).thenReturn(exists);

        assertThat(projectCostService.addOffsetCost(reqVO)).isEqualTo(88L);
        verify(projectCostMapper, never()).insert(any(ErpProjectCostDO.class));
    }

    // ==================== reverseCost ====================

    @Test
    void reverseCost_withVersion_reversesNegativeOriginSymmetrically() {
        ErpProjectCostDO negativeOrigin = ErpProjectCostDO.builder()
                .id(31L)
                .projectId(PROJECT_ID)
                .costType("MATERIAL")
                .costCodeId(0L)
                .sourceType(DocumentBizTypeConstants.PURCHASE_RETURN)
                .sourceId(55L)
                .sourceItemId(0L)
                .amount(new BigDecimal("-400.000000"))
                .businessDate(BIZ_DATE)
                .direction(-1)
                .postingVersion(1)
                .build();
        when(projectCostMapper.selectListUnreversedBySource(
                DocumentBizTypeConstants.PURCHASE_RETURN, 55L, 1))
                .thenReturn(List.of(negativeOrigin));

        projectCostService.reverseCost(DocumentBizTypeConstants.PURCHASE_RETURN, 55L, 1);

        ArgumentCaptor<ErpProjectCostDO> captor = ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper).insert(captor.capture());
        ErpProjectCostDO reversal = captor.getValue();
        assertThat(reversal.getDirection()).isEqualTo(1);
        assertThat(reversal.getAmount()).isEqualByComparingTo("400.000000");
        assertThat(reversal.getReversalOf()).isEqualTo(31L);
        assertThat(reversal.getPostingVersion()).isEqualTo(1);
    }

    @Test
    void reverseCost_nullVersion_throws() {
        assertThatThrownBy(() -> projectCostService.reverseCost(
                DocumentBizTypeConstants.PURCHASE_IN, 20L, null))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getCode())
                .isEqualTo(PROJECT_COST_SOURCE_VERSION_INVALID.getCode());
        verify(projectCostMapper, never()).selectListUnreversedBySource(any(), any(), any());
    }

    @Test
    void versionedReapproval_v1OriginAndReversalCoexistWithV2Origin() {
        // 1. v1 审核写入的原分录
        ErpProjectCostDO v1Origin = ErpProjectCostDO.builder()
                .id(1L)
                .projectId(PROJECT_ID)
                .costType("MATERIAL")
                .costCodeId(0L)
                .sourceType(DocumentBizTypeConstants.PURCHASE_IN)
                .sourceId(99L)
                .sourceItemId(0L)
                .amount(new BigDecimal("1000.000000"))
                .businessDate(BIZ_DATE)
                .direction(1)
                .postingVersion(1)
                .build();
        when(projectCostMapper.selectListUnreversedBySource(
                DocumentBizTypeConstants.PURCHASE_IN, 99L, 1)).thenReturn(List.of(v1Origin));
        // 2. v2 改价重审：新版本原分录尚未存在
        ProjectCostSaveReqVO v2ReqVO = buildCostReqVO(DocumentBizTypeConstants.PURCHASE_IN, 99L,
                new BigDecimal("1200"), 2);
        when(projectCostMapper.selectOriginByKey(DocumentBizTypeConstants.PURCHASE_IN, 99L, 0L, 0L,
                PROJECT_ID, 2)).thenReturn(null);

        projectCostService.reverseCost(DocumentBizTypeConstants.PURCHASE_IN, 99L, 1);
        projectCostService.addCost(v2ReqVO);

        ArgumentCaptor<ErpProjectCostDO> captor = ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper, times(2)).insert(captor.capture());
        List<ErpProjectCostDO> inserted = captor.getAllValues();
        // v1 反向分录永久保留
        assertThat(inserted.get(0).getReversalOf()).isEqualTo(1L);
        assertThat(inserted.get(0).getPostingVersion()).isEqualTo(1);
        assertThat(inserted.get(0).getDirection()).isEqualTo(-1);
        assertThat(inserted.get(0).getAmount()).isEqualByComparingTo("-1000.000000");
        // v2 全新原分录共存
        assertThat(inserted.get(1).getReversalOf()).isNull();
        assertThat(inserted.get(1).getPostingVersion()).isEqualTo(2);
        assertThat(inserted.get(1).getDirection()).isEqualTo(1);
        assertThat(inserted.get(1).getAmount()).isEqualByComparingTo("1200.000000");
    }

    // ==================== reverseCostBySourceItem / reactivateCost ====================

    @Test
    void reactivateCost_logicallyDeletesReversalsBySourceItem() {
        projectCostService.reactivateCost(DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);

        verify(projectCostMapper).reactivateBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);
    }

    @Test
    void reverseCostBySourceItem_insertsReversalForMatchedCost() {
        ErpProjectCostDO original = ErpProjectCostDO.builder()
                .id(1L)
                .projectId(2L)
                .costType("TAX")
                .costCodeId(0L)
                .sourceType(DocumentBizTypeConstants.PAYMENT)
                .sourceId(PAYMENT_ID)
                .sourceItemId(ITEM_ID)
                .amount(new BigDecimal("50.000000"))
                .businessDate(BIZ_DATE)
                .direction(1)
                .postingVersion(0)
                .build();
        when(projectCostMapper.selectListUnreversedBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID))
                .thenReturn(List.of(original));

        projectCostService.reverseCostBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);

        ArgumentCaptor<ErpProjectCostDO> captor =
                ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper).insert(captor.capture());
        ErpProjectCostDO reversal = captor.getValue();
        assertThat(reversal.getDirection()).isEqualTo(-1);
        assertThat(reversal.getReversalOf()).isEqualTo(1L);
        assertThat(reversal.getAmount()).isEqualByComparingTo("-50.000000");
        assertThat(reversal.getSourceType()).isEqualTo(DocumentBizTypeConstants.PAYMENT);
        assertThat(reversal.getSourceId()).isEqualTo(PAYMENT_ID);
        assertThat(reversal.getSourceItemId()).isEqualTo(ITEM_ID);
        assertThat(reversal.getCostType()).isEqualTo("TAX");
    }

    @Test
    void getProjectCostPage_fillsSourceNoViaDocumentNoResolver() {
        ProjectCostPageReqVO reqVO = new ProjectCostPageReqVO();
        ErpProjectCostDO cost = ErpProjectCostDO.builder()
                .id(10L)
                .projectId(PROJECT_ID)
                .costType("TAX")
                .costCodeId(1L)
                .sourceType(DocumentBizTypeConstants.PAYMENT)
                .sourceId(PAYMENT_ID)
                .amount(new BigDecimal("50.000000"))
                .businessDate(BIZ_DATE)
                .direction(1)
                .build();
        when(projectCostMapper.selectPage(reqVO)).thenReturn(new PageResult<>(List.of(cost), 1L));
        when(projectService.getProjectList(anyCollection()))
                .thenReturn(List.of(ErpProjectDO.builder().id(PROJECT_ID).name("一号工程").build()));
        when(costCodeService.getCostCodeList(anyCollection()))
                .thenReturn(List.of(ErpFinCostCodeDO.builder().id(1L).name("税费").build()));
        when(documentNoResolver.resolveDocumentNos(Map.of(DocumentBizTypeConstants.PAYMENT, Set.of(PAYMENT_ID))))
                .thenReturn(Map.of(DocumentBizTypeConstants.PAYMENT, Map.of(PAYMENT_ID, "FK20261118000001")));

        PageResult<ProjectCostRespVO> page = projectCostService.getProjectCostPage(reqVO);

        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getList().get(0).getSourceNo()).isEqualTo("FK20261118000001");
        assertThat(page.getList().get(0).getProjectName()).isEqualTo("一号工程");
        assertThat(page.getList().get(0).getCostCodeName()).isEqualTo("税费");
    }

    // ==================== helper ====================

    private static ProjectCostSaveReqVO buildCostReqVO(String sourceType, Long sourceId,
                                                       BigDecimal amount, Integer postingVersion) {
        ProjectCostSaveReqVO reqVO = new ProjectCostSaveReqVO();
        fill(reqVO, sourceType, sourceId, amount, postingVersion);
        return reqVO;
    }

    private static void fill(ProjectCostSaveReqVO reqVO, String sourceType, Long sourceId,
                             BigDecimal amount, Integer postingVersion) {
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setCostType("MATERIAL");
        reqVO.setCostCodeId(0L);
        reqVO.setSourceType(sourceType);
        reqVO.setSourceId(sourceId);
        reqVO.setSourceItemId(0L);
        reqVO.setPostingVersion(postingVersion);
        reqVO.setAmount(amount);
        reqVO.setBusinessDate(BIZ_DATE);
        reqVO.setRemark("测试");
    }

}
