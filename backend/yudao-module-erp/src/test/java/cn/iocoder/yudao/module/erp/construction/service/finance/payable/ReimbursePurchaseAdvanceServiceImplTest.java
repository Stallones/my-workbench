package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePurchaseInRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_PURCHASE_IN_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_UNSETTLE_FAIL_STATUS;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_PROCESS_FAIL_EXISTS_REIMBURSE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ReimbursePurchaseAdvanceServiceImpl} 单元测试：验证定向预占查询、DB-1 升序加锁与回写/回退。
 */
@ExtendWith(MockitoExtension.class)
class ReimbursePurchaseAdvanceServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseInDO.class);
    }

    @InjectMocks
    private ReimbursePurchaseAdvanceServiceImpl advanceService;

    @Mock
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpSupplierMapper supplierMapper;
    @Mock
    private ErpProjectService projectService;

    @Test
    void resolvePendingTransfers_queriesApprovedOnlyAndExcludesSelf() {
        when(reimburseMapper.selectListByStatus(ReimburseStatusEnum.APPROVED.getStatus()))
                .thenReturn(List.of(
                        ErpFinReimburseDO.builder().id(10L).approvedAmount(new BigDecimal("100")).build(),
                        ErpFinReimburseDO.builder().id(20L).approvedAmount(new BigDecimal("300")).build()));
        when(reimbursePurchaseInMapper.selectListByReimburseIds(Set.of(20L))).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(20L).purchaseInId(2L)
                        .amount(new BigDecimal("300")).build()));

        Map<Long, BigDecimal> pending = advanceService.resolvePendingTransfers(10L);
        assertThat(pending).containsOnlyKeys(2L);
        assertThat(pending.get(2L)).isEqualByComparingTo("300.000000");
        verify(reimbursePurchaseInMapper, never()).selectListByReimburseIds(Set.of(10L, 20L));
    }

    @Test
    void validateAvailabilityForApproval_locksAscendingAndRejectsOverAllocation() {
        when(reimbursePurchaseInMapper.selectListByReimburseId(10L)).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(10L).purchaseInId(30L)
                        .amount(new BigDecimal("200")).build(),
                ErpFinReimbursePurchaseInDO.builder().reimburseId(10L).purchaseInId(10L)
                        .amount(new BigDecimal("100")).build()));
        when(reimburseMapper.selectListByStatus(ReimburseStatusEnum.APPROVED.getStatus()))
                .thenReturn(Collections.emptyList());
        when(purchaseInMapper.selectByIdForUpdate(10L)).thenReturn(ErpPurchaseInDO.builder()
                .id(10L).status(ErpAuditStatus.APPROVE.getStatus())
                .totalPrice(new BigDecimal("500")).paymentPrice(BigDecimal.ZERO).build());
        when(purchaseInMapper.selectByIdForUpdate(30L)).thenReturn(ErpPurchaseInDO.builder()
                .id(30L).status(ErpAuditStatus.APPROVE.getStatus())
                .totalPrice(new BigDecimal("500")).paymentPrice(BigDecimal.ZERO).build());

        advanceService.validateAvailabilityForApproval(10L, new BigDecimal("300"));
        InOrder ordered = inOrder(purchaseInMapper);
        ordered.verify(purchaseInMapper).selectByIdForUpdate(10L);
        ordered.verify(purchaseInMapper).selectByIdForUpdate(30L);

        when(reimburseMapper.selectListByStatus(ReimburseStatusEnum.APPROVED.getStatus()))
                .thenReturn(List.of(ErpFinReimburseDO.builder().id(99L).approvedAmount(new BigDecimal("450")).build()));
        when(reimbursePurchaseInMapper.selectListByReimburseIds(Set.of(99L))).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(99L).purchaseInId(10L)
                        .amount(new BigDecimal("450")).build()));

        assertThatThrownBy(() -> advanceService.validateAvailabilityForApproval(10L, new BigDecimal("300")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_PURCHASE_IN_AMOUNT_INVALID.getCode());
    }

    @Test
    void settleAndRevertLinks_updateAndClearAdvanceReimburseId() {
        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(55L).approvedAmount(new BigDecimal("250")).build();
        when(reimbursePurchaseInMapper.selectListByReimburseId(55L)).thenReturn(Collections.emptyList());
        assertThat(advanceService.settleLinksIfPresent(reimburse)).isFalse();

        when(reimbursePurchaseInMapper.selectListByReimburseId(55L)).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(55L).purchaseInId(20L)
                        .amount(new BigDecimal("150")).build(),
                ErpFinReimbursePurchaseInDO.builder().reimburseId(55L).purchaseInId(10L)
                        .amount(new BigDecimal("100")).build()));
        ErpPurchaseInDO in10 = ErpPurchaseInDO.builder().id(10L).status(ErpAuditStatus.APPROVE.getStatus())
                .totalPrice(new BigDecimal("300")).paymentPrice(BigDecimal.ZERO).build();
        ErpPurchaseInDO in20 = ErpPurchaseInDO.builder().id(20L).status(ErpAuditStatus.APPROVE.getStatus())
                .totalPrice(new BigDecimal("300")).paymentPrice(BigDecimal.ZERO).build();
        when(purchaseInMapper.selectByIdForUpdate(10L)).thenReturn(in10);
        when(purchaseInMapper.selectByIdForUpdate(20L)).thenReturn(in20);

        assertThat(advanceService.settleLinksIfPresent(reimburse)).isTrue();
        InOrder ordered = inOrder(purchaseInMapper);
        ordered.verify(purchaseInMapper).selectByIdForUpdate(10L);
        ordered.verify(purchaseInMapper).updateById(any(ErpPurchaseInDO.class));
        ordered.verify(purchaseInMapper).selectByIdForUpdate(20L);
        ordered.verify(purchaseInMapper).updateById(any(ErpPurchaseInDO.class));

        in10.setPaymentPrice(new BigDecimal("100"));
        in10.setAdvanceReimburseId(55L);
        in20.setPaymentPrice(new BigDecimal("150"));
        in20.setAdvanceReimburseId(88L);
        advanceService.revertLinks(reimburse);

        ArgumentCaptor<LambdaUpdateWrapper<ErpPurchaseInDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(purchaseInMapper, org.mockito.Mockito.times(2)).update(isNull(), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getAllValues().get(0).getSqlSet()).contains("advance_reimburse_id");
        assertThat(wrapperCaptor.getAllValues().get(1).getSqlSet()).doesNotContain("advance_reimburse_id");

        in10.setPaymentPrice(new BigDecimal("20"));
        assertThatThrownBy(() -> advanceService.revertLinks(reimburse))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REIMBURSE_UNSETTLE_FAIL_STATUS.getCode());
    }

    @Test
    void validateNoActiveReimburseLink_blocksNonVoidedAndAllowsVoided() {
        when(reimbursePurchaseInMapper.selectListByPurchaseInId(100L)).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(1L).purchaseInId(100L).build()));
        when(reimburseMapper.selectBatchIds(Set.of(1L))).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(1L).status(ReimburseStatusEnum.VOIDED.getStatus()).build()));
        advanceService.validateNoActiveReimburseLink(100L);

        when(reimburseMapper.selectBatchIds(Set.of(1L))).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(1L).status(ReimburseStatusEnum.DRAFT.getStatus()).build()));
        assertThatThrownBy(() -> advanceService.validateNoActiveReimburseLink(100L))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_PROCESS_FAIL_EXISTS_REIMBURSE.getCode());
    }

    @Test
    void buildPurchaseInRespVOMap_andEligibleList_hydrateProjectAndSupplier() {
        ErpPurchaseInDO in10 = ErpPurchaseInDO.builder()
                .id(10L).no("CGRK-10").projectId(1L).supplierId(2L)
                .settlementMode("PRIVATE_ADVANCE").advancePayerName("张三")
                .totalPrice(new BigDecimal("400")).paymentPrice(new BigDecimal("100")).build();
        when(purchaseInMapper.selectListEligibleForReimburse(1L, "abc")).thenReturn(List.of(in10));
        when(projectService.getProjectList(Set.of(1L))).thenReturn(List.of(ErpProjectDO.builder().id(1L).name("一期").build()));
        when(supplierMapper.selectBatchIds(Set.of(2L))).thenReturn(List.of(ErpSupplierDO.builder().id(2L).name("钢材厂").build()));

        List<ReimbursePurchaseInRespVO> eligible = advanceService.getEligiblePurchaseInList(1L, " abc ");
        assertThat(eligible).singleElement().satisfies(vo -> {
            assertThat(vo.getProjectName()).isEqualTo("一期");
            assertThat(vo.getSupplierName()).isEqualTo("钢材厂");
            assertThat(vo.getRemainingAmount()).isEqualByComparingTo("300.000000");
        });

        ErpFinReimburseDO reimburse = ErpFinReimburseDO.builder()
                .id(5L).status(ReimburseStatusEnum.DRAFT.getStatus()).build();
        when(reimbursePurchaseInMapper.selectListByReimburseIds(Set.of(5L))).thenReturn(List.of(
                ErpFinReimbursePurchaseInDO.builder().reimburseId(5L).purchaseInId(10L)
                        .amount(new BigDecimal("120")).build()));
        when(purchaseInMapper.selectBatchIds(Set.of(10L))).thenReturn(List.of(in10));
        Map<Long, List<ReimbursePurchaseInRespVO>> voMap = advanceService.buildPurchaseInRespVOMap(List.of(reimburse));
        assertThat(voMap.get(5L)).singleElement().satisfies(vo -> {
            assertThat(vo.getAmount()).isEqualByComparingTo("120.000000");
            assertThat(vo.getSupplierName()).isEqualTo("钢材厂");
        });
    }

}
