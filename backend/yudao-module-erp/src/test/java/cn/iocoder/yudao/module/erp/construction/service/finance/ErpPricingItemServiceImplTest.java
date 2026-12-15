package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingCategoryCountRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingFacetRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingSyncRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpPricingItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpContractService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CONTRACT_IN_DELETE_FORBIDDEN;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_CUSTOM_FIELDS_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_IN_USE;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_NOT_BELONG_CONTRACT;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_STANDARD_FIELDS_REQUIRED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PRICING_ITEM_STANDARD_SPEC_DUPLICATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPricingItemServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpPricingItemServiceImplTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long CONTRACT_ID = 200L;

    @Mock
    private ErpPricingItemMapper pricingItemMapper;
    @Mock
    private ErpBoqItemMapper boqItemMapper;
    @Mock
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Mock
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpContractService contractService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpPricingItemServiceImpl pricingItemService;

    @Test
    void validatePricingItemUsable_legacyContractlessItem_cannotCrossProject() {
        ErpPricingItemDO item = ErpPricingItemDO.builder()
                .id(901L).projectId(PROJECT_ID).contractId(0L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(pricingItemMapper.selectById(901L)).thenReturn(item);

        assertThatThrownBy(() -> pricingItemService.validatePricingItemUsable(
                901L, PROJECT_ID + 1, CONTRACT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PRICING_ITEM_NOT_BELONG_CONTRACT.getCode());
    }

    @Test
    void validatePricingItemUsable_globalItem_canBeUsedAcrossProjects() {
        ErpPricingItemDO item = ErpPricingItemDO.builder()
                .id(902L).projectId(0L).contractId(0L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(pricingItemMapper.selectById(902L)).thenReturn(item);

        assertThat(pricingItemService.validatePricingItemUsable(
                902L, PROJECT_ID, CONTRACT_ID)).isSameAs(item);
    }

    @Test
    void createPricingItem_contractOutAutoGeneratesCodeAndAmount() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.PRICING_ITEM_NO_PREFIX)).thenReturn("JJ20261122000001");
        doAnswer(inv -> {
            ErpPricingItemDO row = inv.getArgument(0);
            row.setId(901L);
            return 1;
        }).when(pricingItemMapper).insert(any(ErpPricingItemDO.class));

        PricingItemSaveReqVO req = new PricingItemSaveReqVO();
        req.setProjectId(PROJECT_ID);
        req.setContractId(CONTRACT_ID);
        req.setCategory("LOW_PRESSURE_PIPE");
        req.setName("无缝钢管");
        req.setMaterial("碳钢");
        req.setMaterialGrade("20#");
        req.setConnMethod("电弧焊");
        req.setDn("50mm");
        req.setUnit("米");
        req.setQuantity(new BigDecimal("10"));
        req.setUnitPrice(new BigDecimal("12.50"));

        Long id = pricingItemService.createPricingItem(req);
        assertThat(id).isEqualTo(901L);

        ArgumentCaptor<ErpPricingItemDO> captor = ArgumentCaptor.forClass(ErpPricingItemDO.class);
        verify(pricingItemMapper).insert(captor.capture());
        ErpPricingItemDO saved = captor.getValue();
        assertThat(saved.getScopeType()).isEqualTo("CONTRACT_OUT");
        assertThat(saved.getSpecMode()).isEqualTo("STANDARD");
        assertThat(saved.getCode()).isEqualTo("JJ20261122000001");
        assertThat(saved.getAmount()).isEqualByComparingTo("125");
    }

    @Test
    void updatePricingItem_contractInRejectsLockedPriceChange() {
        ErpPricingItemDO existing = ErpPricingItemDO.builder()
                .id(10L).projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .scopeType("CONTRACT_IN").specMode("STANDARD")
                .boqItemId(1001L).code("DY-0001").category("LOW_PRESSURE_PIPE")
                .name("无缝钢管").unit("米")
                .quantity(new BigDecimal("10")).unitPrice(new BigDecimal("5.19"))
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build();
        when(pricingItemMapper.selectById(10L)).thenReturn(existing);

        PricingItemSaveReqVO req = new PricingItemSaveReqVO();
        req.setId(10L);
        req.setCategory("LOW_PRESSURE_PIPE");
        req.setName("无缝钢管");
        req.setUnitPrice(new BigDecimal("9.99"));

        assertThatThrownBy(() -> pricingItemService.updatePricingItem(req))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_CONTRACT_IN_LOCKED_FIELDS.getCode());
        verifyNoInteractions(boqItemMapper);
    }

    @Test
    void deletePricingItem_contractInForbidden_and_contractOutInUseForbidden() {
        when(pricingItemMapper.selectById(1L)).thenReturn(ErpPricingItemDO.builder()
                .id(1L).scopeType("CONTRACT_IN").build());
        assertThatThrownBy(() -> pricingItemService.deletePricingItem(1L))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_CONTRACT_IN_DELETE_FORBIDDEN.getCode());

        when(pricingItemMapper.selectById(2L)).thenReturn(ErpPricingItemDO.builder()
                .id(2L).scopeType("CONTRACT_OUT").measuredQuantity(BigDecimal.ZERO).build());
        when(measurementItemMapper.selectCountActiveByPricingItemId(2L)).thenReturn(1L);
        assertThatThrownBy(() -> pricingItemService.deletePricingItem(2L))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_IN_USE.getCode());
    }

    @Test
    void syncFromContractBoq_skipsExistingAndZeroChildren_readOnlyOnBoq() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        ErpBoqItemDO existingBoq = ErpBoqItemDO.builder().id(101L).itemType("WORK").materialSource("CONTRACT")
                .category("LOW_PRESSURE").itemCode("DY-0001").itemName("无缝管")
                .quantity(new BigDecimal("10")).unitPrice(new BigDecimal("5")).build();
        ErpBoqItemDO zeroChild = ErpBoqItemDO.builder().id(102L).parentId(100L)
                .itemType("WORK").materialSource("CONTRACT").category("OTHER")
                .itemCode("QT-0001-01").itemName("扁铁")
                .quantity(BigDecimal.ZERO).unitPrice(BigDecimal.ZERO).build();
        ErpBoqItemDO newBoq = ErpBoqItemDO.builder().id(103L).itemType("WORK").materialSource("CONTRACT")
                .category("NON_METAL").itemCode("FJS-0130").itemName("管件")
                .spec("PP管弯头、三通热风焊直径50mm内").material("PP").unit("件")
                .quantity(new BigDecimal("10")).unitPrice(new BigDecimal("22.94")).status(0).build();
        when(boqItemMapper.selectListByContractId(CONTRACT_ID))
                .thenReturn(List.of(existingBoq, zeroChild, newBoq));
        when(pricingItemMapper.selectListByContractId(CONTRACT_ID))
                .thenReturn(List.of(ErpPricingItemDO.builder().id(501L).boqItemId(101L).build()));

        PricingSyncRespVO resp = pricingItemService.syncFromContractBoq(CONTRACT_ID);
        assertThat(resp.getCreatedCount()).isEqualTo(1);
        assertThat(resp.getSkippedCount()).isEqualTo(1);

        ArgumentCaptor<ErpPricingItemDO> captor = ArgumentCaptor.forClass(ErpPricingItemDO.class);
        verify(pricingItemMapper).insert(captor.capture());
        assertThat(captor.getValue().getCategory()).isEqualTo("LOW_PRESSURE_FITTING");
        assertThat(captor.getValue().getDn()).isEqualTo("50mm");
    }

    @Test
    void accumulateMeasured_clampsAtZeroOnReverse() {
        when(pricingItemMapper.selectByIdForUpdate(88L)).thenReturn(ErpPricingItemDO.builder()
                .id(88L).measuredQuantity(new BigDecimal("2")).measuredAmount(new BigDecimal("10")).build());
        pricingItemService.accumulateMeasured(88L, new BigDecimal("-5"), new BigDecimal("-20"));

        ArgumentCaptor<ErpPricingItemDO> captor = ArgumentCaptor.forClass(ErpPricingItemDO.class);
        verify(pricingItemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getMeasuredQuantity()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getMeasuredAmount()).isEqualByComparingTo("0");
    }

    @Test
    void createPricingItem_standardRejectsMissingRequiredFields() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());

        PricingItemSaveReqVO req = new PricingItemSaveReqVO();
        req.setProjectId(PROJECT_ID);
        req.setContractId(CONTRACT_ID);
        req.setCategory("LOW_PRESSURE_PIPE");
        req.setName("无缝钢管");
        req.setMaterial("不锈钢");
        req.setConnMethod("电弧焊");
        req.setDn("100mm");
        req.setUnit("米");
        req.setUnitPrice(new BigDecimal("33.96"));
        // 缺少 materialGrade
        assertThatThrownBy(() -> pricingItemService.createPricingItem(req))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_STANDARD_FIELDS_REQUIRED.getCode());
    }

    @Test
    void createPricingItem_standardRejectsDuplicateWithContractIn() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(pricingItemMapper.selectListByContractStandardSpec(
                CONTRACT_ID, "LOW_PRESSURE_PIPE", "无缝钢管", "不锈钢", "316L", "电弧焊", "100mm"))
                .thenReturn(List.of(ErpPricingItemDO.builder()
                        .id(213L).contractId(CONTRACT_ID).scopeType("CONTRACT_IN").code("DY-0213").build()));

        PricingItemSaveReqVO req = new PricingItemSaveReqVO();
        req.setProjectId(PROJECT_ID);
        req.setContractId(CONTRACT_ID);
        req.setCategory("LOW_PRESSURE_PIPE");
        req.setName("无缝钢管");
        req.setMaterial("不锈钢");
        req.setMaterialGrade("316l");
        req.setConnMethod("电弧焊");
        req.setDn("100");
        req.setUnit("米");
        req.setUnitPrice(new BigDecimal("33.96"));

        assertThatThrownBy(() -> pricingItemService.createPricingItem(req))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_STANDARD_SPEC_DUPLICATE.getCode());
    }

    @Test
    void createPricingItem_customRequiresDescriptionAndUnit() {
        when(contractService.validateContractExists(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());

        PricingItemSaveReqVO invalidReq = new PricingItemSaveReqVO();
        invalidReq.setProjectId(PROJECT_ID);
        invalidReq.setContractId(CONTRACT_ID);
        invalidReq.setCategory("OTHER");
        invalidReq.setName("临时管道支架");
        invalidReq.setUnit("处");
        invalidReq.setUnitPrice(new BigDecimal("180"));
        assertThatThrownBy(() -> pricingItemService.createPricingItem(invalidReq))
                .isInstanceOf(ServiceException.class)
                .extracting("code").isEqualTo(PRICING_ITEM_CUSTOM_FIELDS_REQUIRED.getCode());

        when(noRedisDAO.generate(ErpNoRedisDAO.PRICING_ITEM_NO_PREFIX)).thenReturn("JJ20261122000002");
        doAnswer(inv -> {
            ErpPricingItemDO row = inv.getArgument(0);
            row.setId(902L);
            return 1;
        }).when(pricingItemMapper).insert(any(ErpPricingItemDO.class));
        invalidReq.setDescription("临时管道支架制作安装");
        Long id = pricingItemService.createPricingItem(invalidReq);
        assertThat(id).isEqualTo(902L);
    }

    @Test
    void getCategoryCountsAndFacets_aggregatesTuplesAccurately() {
        ErpPricingItemDO row1 = ErpPricingItemDO.builder()
                .projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .scopeType("CONTRACT_IN").specMode("STANDARD")
                .category("LOW_PRESSURE_PIPE").code("DY-0001").name("无缝钢管")
                .material("碳钢").materialGrade("20#")
                .connMethod("电弧焊").dn("15mm").build();
        ErpPricingItemDO row2 = ErpPricingItemDO.builder()
                .projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .scopeType("CONTRACT_IN").specMode("STANDARD")
                .category("LOW_PRESSURE_PIPE").code("DY-0002").name("无缝钢管")
                .material("碳钢").materialGrade("20#")
                .connMethod("电弧焊").dn("15mm").build();
        ErpPricingItemDO row3 = ErpPricingItemDO.builder()
                .projectId(PROJECT_ID).contractId(CONTRACT_ID)
                .scopeType("CONTRACT_IN").specMode("STANDARD")
                .category("LOW_PRESSURE_FITTING").code("FJS-0130").name("弯头三通")
                .material("PP").materialGrade("PP")
                .connMethod("热风焊").dn("50mm").build();
        when(pricingItemMapper.selectListForCategoryCounts()).thenReturn(List.of(row1, row2, row3));
        when(pricingItemMapper.selectListForFacets(PROJECT_ID, CONTRACT_ID)).thenReturn(List.of(row1, row2, row3));

        List<PricingCategoryCountRespVO> catCounts = pricingItemService.getCategoryCounts();
        assertThat(catCounts).hasSize(2);
        assertThat(catCounts.get(0).getCategory()).isEqualTo("LOW_PRESSURE_PIPE");
        assertThat(catCounts.get(0).getCount()).isEqualTo(2L);
        assertThat(catCounts.get(1).getCategory()).isEqualTo("LOW_PRESSURE_FITTING");
        assertThat(catCounts.get(1).getCount()).isEqualTo(1L);

        List<PricingFacetRespVO> facets = pricingItemService.getFacets(PROJECT_ID, CONTRACT_ID);
        assertThat(facets).hasSize(2);
        assertThat(facets.get(0).getName()).isEqualTo("无缝钢管");
        assertThat(facets.get(0).getSampleCode()).isEqualTo("DY-0001");
        assertThat(facets.get(0).getCount()).isEqualTo(2L);
        assertThat(facets.get(1).getDn()).isEqualTo("50mm");
        assertThat(facets.get(1).getSampleCode()).isEqualTo("FJS-0130");
        assertThat(facets.get(1).getCount()).isEqualTo(1L);
    }

}
