package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkLinkDeductReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.rework.EngReworkSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkLiabilityEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngReworkStatusEnum;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_NOT_BELONG_CONTRACT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_EXCEED_TOTAL;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_HAS_DEDUCT_CANNOT_CHANGE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_NOT_OWNER_LIABILITY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REWORK_SUPPLIER_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpEngReworkServiceImpl} 的单元测试
 *
 * 覆盖：供应商责任必填供应商、非甲方原因不可计量抢占、关联扣款累计不超核算金额。
 */
@ExtendWith(MockitoExtension.class)
class ErpEngReworkServiceImplTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long CONTRACT_ID = 200L;
    private static final Long REWORK_ID = 500L;
    private static final LocalDateTime CONFIRM_TIME = LocalDateTime.of(2026, 11, 11, 9, 30);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpEngReworkDO.class);
    }

    @Mock
    private ErpEngReworkMapper reworkMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpDocumentAttachmentService documentAttachmentService;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpConfirmUserSupport confirmUserSupport;

    @InjectMocks
    private ErpEngReworkServiceImpl reworkService;

    @Test
    void createRework_supplierWithoutSupplier_throws() {
        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SUPPLIER.getType());
        reqVO.setSupplierId(null);

        assertThatThrownBy(() -> reworkService.createRework(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_SUPPLIER_REQUIRED.getCode());
        verifyNoInteractions(reworkMapper);
    }

    @Test
    void createRework_negotiatedLineWithoutBoqOrQuota() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(
                cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO.builder()
                        .id(CONTRACT_ID)
                        .projectId(PROJECT_ID)
                        .contractType(cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum.OWNER.getType())
                        .status(cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum.EFFECTIVE.getStatus())
                        .build());
        when(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX)).thenReturn("FG20261121000001");
        doAnswer(invocation -> {
            ErpEngReworkDO rework = invocation.getArgument(0);
            rework.setId(REWORK_ID);
            return 1;
        }).when(reworkMapper).insert(any(ErpEngReworkDO.class));

        EngReworkSaveReqVO reqVO = new EngReworkSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setLiabilityType(EngReworkLiabilityEnum.OWNER.getType());
        reqVO.setTitle("甲方原因返工");
        reqVO.setOccurDate(LocalDate.of(2026, 11, 20));
        reqVO.setPeriodYm("2026-11");
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource("NEGOTIATED");
        item.setQuantity(new BigDecimal("1"));
        item.setItemName("不锈钢法兰更换");
        item.setUnit("项");
        item.setUnitPrice(new BigDecimal("800"));
        reqVO.setItems(List.of(item));

        Long id = reworkService.createRework(reqVO);

        assertThat(id).isEqualTo(REWORK_ID);
        org.mockito.ArgumentCaptor<ErpEngReworkDO> reworkCaptor =
                org.mockito.ArgumentCaptor.forClass(ErpEngReworkDO.class);
        verify(reworkMapper).insert(reworkCaptor.capture());
        assertThat(reworkCaptor.getValue().getTotalAmount()).isEqualByComparingTo("800.00");
        org.mockito.ArgumentCaptor<cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO>
                itemCaptor = org.mockito.ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngReworkItemDO.class);
        verify(reworkItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPricingSource()).isEqualTo("NEGOTIATED");
        assertThat(itemCaptor.getValue().getBoqItemId()).isNull();
        assertThat(itemCaptor.getValue().getQuotaId()).isNull();
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("800.00");
    }

    @Test
    void claimForMeasurement_notOwnerLiability_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .liabilityType(EngReworkLiabilityEnum.SELF.getType())
                .status(10)
                .totalAmount(new BigDecimal("100.00"))
                .build());

        assertThatThrownBy(() -> reworkService.claimForMeasurement(REWORK_ID, 900L,
                CONTRACT_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_NOT_OWNER_LIABILITY.getCode());
        verify(reworkMapper, never()).claimForMeasurement(anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    void linkDeduct_exceedTotal_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(reworkDO(
                "100.00", "80.00"));
        EngReworkLinkDeductReqVO reqVO = linkDeductReq("50.00");

        assertThatThrownBy(() -> reworkService.linkDeduct(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_DEDUCT_EXCEED_TOTAL.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void linkDeduct_otherEntryManually_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(reworkDO(
                "100.00", "0.00"));
        EngReworkLinkDeductReqVO reqVO = linkDeductReq("10.00");
        reqVO.setSourceType("OTHER_ENTRY");

        assertThatThrownBy(() -> reworkService.linkDeduct(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        REWORK_DEDUCT_SOURCE_MANUAL_FORBIDDEN.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void unconfirmRework_withDeduct_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(10)
                .totalAmount(new BigDecimal("100.00"))
                .deductAmount(new BigDecimal("30.00"))
                .build());

        assertThatThrownBy(() -> reworkService.unconfirmRework(REWORK_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_HAS_DEDUCT_CANNOT_CHANGE.getCode());
        verify(reworkMapper, never()).update(any(), any());
    }

    @Test
    void confirmRework_writesConfirmUserAndFallbackNickname() {
        ErpEngReworkDO rework = reworkDO("600.00", "0");
        rework.setStatus(EngReworkStatusEnum.DRAFT.getStatus());
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(rework);
        when(reworkItemMapper.selectListByReworkId(REWORK_ID))
                .thenReturn(List.of(ErpEngReworkItemDO.builder().id(1L).build()));
        when(reworkMapper.update(isNull(), any())).thenReturn(1);
        when(confirmUserSupport.currentStamp())
                .thenReturn(new ErpConfirmUserSupport.ConfirmStamp(903L, "赵六", CONFIRM_TIME));

        reworkService.confirmRework(REWORK_ID);

        ArgumentCaptor<LambdaUpdateWrapper<ErpEngReworkDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(reworkMapper).update(isNull(), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs().values())
                .contains(903L, "赵六", CONFIRM_TIME);
    }

    @Test
    void getReworkDetail_resolvesLatestConfirmUserNickname() {
        ErpEngReworkDO rework = reworkDO("600.00", "0");
        rework.setConfirmUserId(903L);
        rework.setConfirmedBy("旧昵称");
        when(reworkMapper.selectById(REWORK_ID)).thenReturn(rework);
        when(reworkItemMapper.selectListByReworkId(REWORK_ID)).thenReturn(List.of());
        when(documentAttachmentService.listByBiz(anyString(), anyLong())).thenReturn(List.of());
        when(projectService.getProjectList(any())).thenReturn(List.of());
        when(confirmUserSupport.resolveUserNicknameMap(any()))
                .thenReturn(Map.of(903L, "新昵称"));
        when(confirmUserSupport.resolveDisplayConfirmedBy(903L, "旧昵称", Map.of(903L, "新昵称")))
                .thenReturn("新昵称");

        EngReworkRespVO result = reworkService.getReworkDetail(REWORK_ID);

        assertThat(result.getConfirmUserId()).isEqualTo(903L);
        assertThat(result.getConfirmedBy()).isEqualTo("新昵称");
    }

    @Test
    void deleteRework_withDeduct_throws() {
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(0)
                .totalAmount(new BigDecimal("100.00"))
                .deductAmount(new BigDecimal("30.00"))
                .build());

        assertThatThrownBy(() -> reworkService.deleteRework(REWORK_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", REWORK_HAS_DEDUCT_CANNOT_CHANGE.getCode());
        verify(reworkMapper, never()).deleteById(anyLong());
    }

    @Test
    void addDeductClaim_secondOtherEntry_keepsTypeAndAllowsDifferentSourceId() {
        ErpEngReworkDO rework = reworkDO("100.00", "40.00");
        rework.setDeductSourceType("OTHER_ENTRY");
        rework.setDeductSourceId(910L);
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(rework);

        reworkService.addDeductClaim(REWORK_ID, "OTHER_ENTRY", 911L, new BigDecimal("10.00"));

        verify(reworkMapper).update(isNull(), any());
    }

    @Test
    void reverseDeductClaim_secondOtherEntry_allowsDifferentSourceId() {
        ErpEngReworkDO rework = reworkDO("100.00", "40.00");
        rework.setDeductSourceType("OTHER_ENTRY");
        rework.setDeductSourceId(911L);
        when(reworkMapper.selectByIdForUpdate(REWORK_ID)).thenReturn(rework);

        reworkService.reverseDeductClaim(REWORK_ID, "OTHER_ENTRY", 910L, new BigDecimal("10.00"));

        verify(reworkMapper).update(isNull(), any());
    }

    @Test
    void createRework_omittedPricingSourceAndUnit_defaultsToNegotiatedAndXiang() {
        when(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX)).thenReturn("FG20261121000002");
        doAnswer(invocation -> {
            ErpEngReworkDO rework = invocation.getArgument(0);
            rework.setId(REWORK_ID);
            return 1;
        }).when(reworkMapper).insert(any(ErpEngReworkDO.class));

        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SELF.getType());
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource(null);
        item.setQuantity(new BigDecimal("2"));
        item.setItemName("临时支撑拆除");
        item.setUnit(null);
        item.setUnitPrice(new BigDecimal("300"));
        reqVO.setItems(List.of(item));

        reworkService.createRework(reqVO);

        org.mockito.ArgumentCaptor<ErpEngReworkItemDO> itemCaptor =
                org.mockito.ArgumentCaptor.forClass(ErpEngReworkItemDO.class);
        verify(reworkItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getPricingSource()).isEqualTo("NEGOTIATED");
        assertThat(itemCaptor.getValue().getUnit()).isEqualTo("项");
        assertThat(itemCaptor.getValue().getAmount()).isEqualByComparingTo("600.00");
    }

    @Test
    void createRework_selfWithoutContract_allowsSameProjectAndPublicPricingItem() {
        when(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX)).thenReturn("FG20261121000003");
        doAnswer(invocation -> {
            ErpEngReworkDO rework = invocation.getArgument(0);
            rework.setId(REWORK_ID);
            return 1;
        }).when(reworkMapper).insert(any(ErpEngReworkDO.class));
        ErpPricingItemDO projItem = ErpPricingItemDO.builder()
                .id(77L).projectId(PROJECT_ID).contractId(CONTRACT_ID).scopeType("CONTRACT_OUT")
                .code("DE-PROJ").name("项目计价项").unit("m").unitPrice(new BigDecimal("100"))
                .status(0).build();
        ErpPricingItemDO pubItem = ErpPricingItemDO.builder()
                .id(78L).projectId(0L).contractId(0L).scopeType("CONTRACT_OUT")
                .code("DE-PUB").name("通用计价项").unit("项").unitPrice(new BigDecimal("200"))
                .status(0).build();
        when(pricingItemService.resolveForDocument(77L, PROJECT_ID, null))
                .thenReturn(new ErpPricingItemService.ResolvedPricingItem(projItem, false, "QUOTA", ""));
        when(pricingItemService.resolveForDocument(78L, PROJECT_ID, null))
                .thenReturn(new ErpPricingItemService.ResolvedPricingItem(pubItem, false, "QUOTA", ""));

        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SELF.getType());
        reqVO.setContractId(null);
        EngReworkItemSaveReqVO item1 = new EngReworkItemSaveReqVO();
        item1.setPricingItemId(77L);
        item1.setQuantity(new BigDecimal("1"));
        EngReworkItemSaveReqVO item2 = new EngReworkItemSaveReqVO();
        item2.setPricingItemId(78L);
        item2.setQuantity(new BigDecimal("1"));
        reqVO.setItems(List.of(item1, item2));

        Long id = reworkService.createRework(reqVO);

        assertThat(id).isEqualTo(REWORK_ID);
        verify(reworkItemMapper, times(2)).insert(any(ErpEngReworkItemDO.class));
    }

    @Test
    void createRework_selfWithoutContract_otherProjectPricingItem_throws() {
        when(pricingItemService.resolveForDocument(79L, PROJECT_ID, null))
                .thenThrow(new ServiceException(PRICING_ITEM_NOT_BELONG_CONTRACT));

        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SELF.getType());
        reqVO.setContractId(null);
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingItemId(79L);
        item.setQuantity(new BigDecimal("1"));
        reqVO.setItems(List.of(item));

        assertThatThrownBy(() -> reworkService.createRework(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PRICING_ITEM_NOT_BELONG_CONTRACT.getCode());
        verify(reworkMapper, never()).insert(any(ErpEngReworkDO.class));
    }

    @Test
    void createRework_legacyQuotaIdWithoutPricingItemId_rejected() {
        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.SELF.getType());
        reqVO.setContractId(null);
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource("QUOTA");
        item.setQuotaId(79L);
        item.setQuantity(new BigDecimal("1"));
        reqVO.setItems(List.of(item));

        assertThatThrownBy(() -> reworkService.createRework(reqVO))
                .isInstanceOf(ServiceException.class);
        verify(reworkMapper, never()).insert(any(ErpEngReworkDO.class));
    }

    @Test
    void createRework_pricingItemContractOut() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.REWORK_NO_PREFIX)).thenReturn("FG20261122000099");
        doAnswer(inv -> {
            ((ErpEngReworkDO) inv.getArgument(0)).setId(REWORK_ID);
            return 1;
        }).when(reworkMapper).insert(any(ErpEngReworkDO.class));
        ErpPricingItemDO pricingItem = ErpPricingItemDO.builder()
                .id(802L).scopeType("CONTRACT_OUT").specMode("STANDARD")
                .code("JJ001").name("弯头三通").material("PP").materialGrade("PP")
                .connMethod("热风焊").dn("50mm").unit("件").unitPrice(new BigDecimal("22.94")).build();
        when(pricingItemService.resolveForDocument(802L, PROJECT_ID, CONTRACT_ID))
                .thenReturn(new ErpPricingItemService.ResolvedPricingItem(
                        pricingItem, false, "QUOTA", "PP 热风焊 50mm"));

        EngReworkSaveReqVO reqVO = reworkReq(EngReworkLiabilityEnum.OWNER.getType());
        reqVO.setContractId(CONTRACT_ID);
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingItemId(802L);
        item.setQuantity(new BigDecimal("2"));
        reqVO.setItems(List.of(item));

        reworkService.createRework(reqVO);

        ArgumentCaptor<ErpEngReworkItemDO> itemCaptor = ArgumentCaptor.forClass(ErpEngReworkItemDO.class);
        verify(reworkItemMapper).insert(itemCaptor.capture());
        ErpEngReworkItemDO saved = itemCaptor.getValue();
        assertThat(saved.getPricingItemId()).isEqualTo(802L);
        assertThat(saved.getPricingSource()).isEqualTo("QUOTA");
        assertThat(saved.getBoqItemId()).isNull();
        assertThat(saved.getQuotaId()).isNull();
        assertThat(saved.getSpec()).isEqualTo("PP 热风焊 50mm");
        assertThat(saved.getAmount()).isEqualByComparingTo("45.88");
    }

    private static ErpEngReworkDO reworkDO(String totalAmount, String deductAmount) {
        return ErpEngReworkDO.builder()
                .id(REWORK_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .liabilityType(EngReworkLiabilityEnum.SUPPLIER.getType())
                .status(10)
                .totalAmount(new BigDecimal(totalAmount))
                .deductAmount(new BigDecimal(deductAmount))
                .build();
    }

    private static EngReworkSaveReqVO reworkReq(String liabilityType) {
        EngReworkSaveReqVO reqVO = new EngReworkSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setLiabilityType(liabilityType);
        reqVO.setTitle("管道焊口返工");
        reqVO.setOccurDate(LocalDate.of(2026, 11, 20));
        reqVO.setPeriodYm("2026-11");
        EngReworkItemSaveReqVO item = new EngReworkItemSaveReqVO();
        item.setPricingSource("QUOTA");
        item.setQuotaId(77L);
        item.setQuantity(new BigDecimal("1"));
        reqVO.setItems(List.of(item));
        return reqVO;
    }

    private static EngReworkLinkDeductReqVO linkDeductReq(String amount) {
        EngReworkLinkDeductReqVO reqVO = new EngReworkLinkDeductReqVO();
        reqVO.setReworkId(REWORK_ID);
        reqVO.setSourceType("PAYROLL");
        reqVO.setSourceId(910L);
        reqVO.setAmount(new BigDecimal(amount));
        reqVO.setNote("工资扣款");
        return reqVO;
    }

}
