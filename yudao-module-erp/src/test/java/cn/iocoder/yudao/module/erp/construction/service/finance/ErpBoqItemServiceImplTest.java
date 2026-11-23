package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.MaterialItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngReworkItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockOutItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BoqCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_LEDGER_BOQ_ITEM_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpBoqItemServiceImpl} 的单元测试：编码唯一、已计量禁改删、父子结构
 */
@ExtendWith(MockitoExtension.class)
class ErpBoqItemServiceImplTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long CONTRACT_ID = 2L;
    private static final Long ITEM_ID = 3L;
    private static final Long PARENT_ID = 4L;
    private static final Long OTHER_CONTRACT_ID = 5L;

    @Mock
    private ErpBoqItemMapper boqItemMapper;
    @Mock
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Mock
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpStockBatchItemMapper stockBatchItemMapper;
    @Mock
    private ErpStockInItemMapper stockInItemMapper;
    @Mock
    private ErpStockOutItemMapper stockOutItemMapper;
    @Mock
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Mock
    private ErpEngReworkItemMapper reworkItemMapper;
    @Mock
    private ErpEngineeringConsumptionMapper consumptionMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpBoqItemServiceImpl boqItemService;

    @Test
    void createBoqItem_generatesNoAndCalculatesAmount() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", null)).thenReturn(0L);
        when(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX)).thenReturn("QD20261118000001");
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setParentId(null);

        boqItemService.createBoqItem(createReqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).insert(captor.capture());
        ErpBoqItemDO item = captor.getValue();
        assertThat(item.getNo()).isEqualTo("QD20261118000001");
        assertThat(item.getParentId()).isZero();
        assertThat(item.getStatus()).isEqualTo(BoqItemStatusEnum.ENABLED.getStatus());
        assertThat(item.getSort()).isZero();
        assertThat(item.getCategory()).isEqualTo(BoqCategoryEnum.OTHER.getCategory());
        assertThat(item.getAmount()).isEqualByComparingTo("50000.000000");
        assertThat(item.getMeasuredQuantity()).isEqualByComparingTo("0.000000");
        // WORK 行强制 CONTRACT 来源
        assertThat(item.getMaterialSource()).isEqualTo("CONTRACT");
        verify(documentEventService).record(eq("BOQ_ITEM"), eq(item.getId()), eq("CREATE"),
                isNull(), eq(BoqItemStatusEnum.ENABLED.getStatus()), isNull(), isNull(), isNull());
    }

    @Test
    void createBoqItem_acceptsCategoryGroupAndExtFields() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0102", null)).thenReturn(0L);
        when(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX)).thenReturn("QD20261118000003");
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE002", "0102", "1", "1000");
        createReqVO.setCategory(BoqCategoryEnum.EQUIPMENT.getCategory());
        createReqVO.setGroupName("一、设备安装");
        createReqVO.setSpec("PN16 DN50");
        createReqVO.setMaterial("304");
        createReqVO.setExt1("0.24");
        createReqVO.setExt2("3");

        boqItemService.createBoqItem(createReqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).insert(captor.capture());
        ErpBoqItemDO item = captor.getValue();
        assertThat(item.getCategory()).isEqualTo(BoqCategoryEnum.EQUIPMENT.getCategory());
        assertThat(item.getGroupName()).isEqualTo("一、设备安装");
        assertThat(item.getSpec()).isEqualTo("PN16 DN50");
        assertThat(item.getMaterial()).isEqualTo("304");
        assertThat(item.getExt1()).isEqualTo("0.24");
        assertThat(item.getExt2()).isEqualTo("3");
    }

    @Test
    void createBoqItem_categoryInvalid_throws() {
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setCategory("UNKNOWN");

        assertThatThrownBy(() -> boqItemService.createBoqItem(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CATEGORY_INVALID.getCode());
    }

    @Test
    void createBoqItem_duplicateItemCode_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", null)).thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.createBoqItem(buildReqVO("HANDMADE001", "0101", "100", "500")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_ITEM_CODE_EXISTS.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void createBoqItem_contractNotEffective_throws() {
        ErpContractDO contract = effectiveContract();
        contract.setStatus(ContractStatusEnum.DRAFT.getStatus());
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(contract);

        assertThatThrownBy(() -> boqItemService.createBoqItem(buildReqVO("HANDMADE001", "0101", "100", "500")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_INVALID.getCode());
    }

    @Test
    void createBoqItem_parentFromOtherContract_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectById(PARENT_ID)).thenReturn(ErpBoqItemDO.builder()
                .id(PARENT_ID)
                .contractId(OTHER_CONTRACT_ID)
                .build());
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setParentId(PARENT_ID);

        assertThatThrownBy(() -> boqItemService.createBoqItem(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PARENT_INVALID.getCode());
    }

    @Test
    void createBoqItem_parentMeasured_enabledChild_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectById(PARENT_ID)).thenReturn(ErpBoqItemDO.builder()
                .id(PARENT_ID)
                .contractId(CONTRACT_ID)
                .measuredQuantity(new BigDecimal("10"))
                .build());
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setParentId(PARENT_ID);

        assertThatThrownBy(() -> boqItemService.createBoqItem(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PARENT_MEASURED.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void createBoqItem_parentMeasured_disabledChild_allowed() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectById(PARENT_ID)).thenReturn(ErpBoqItemDO.builder()
                .id(PARENT_ID)
                .contractId(CONTRACT_ID)
                .measuredQuantity(new BigDecimal("10"))
                .build());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", null)).thenReturn(0L);
        when(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX)).thenReturn("QD20261118000002");
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setParentId(PARENT_ID);
        createReqVO.setStatus(BoqItemStatusEnum.DISABLED.getStatus());

        boqItemService.createBoqItem(createReqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(BoqItemStatusEnum.DISABLED.getStatus());
        assertThat(captor.getValue().getParentId()).isEqualTo(PARENT_ID);
    }

    @Test
    void updateBoqItem_enableChildUnderMeasuredParent_throws() {
        ErpBoqItemDO oldItem = measuredItem("0");
        oldItem.setStatus(BoqItemStatusEnum.DISABLED.getStatus());
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(oldItem);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectById(PARENT_ID)).thenReturn(ErpBoqItemDO.builder()
                .id(PARENT_ID)
                .contractId(CONTRACT_ID)
                .measuredQuantity(new BigDecimal("10"))
                .build());
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setParentId(PARENT_ID);
        updateReqVO.setStatus(BoqItemStatusEnum.ENABLED.getStatus());

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PARENT_MEASURED.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateBoqItem_parentWithChildrenCannotChangeContract() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(1L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setContractId(OTHER_CONTRACT_ID);

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_CHANGE_HAS_CHILDREN.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateBoqItem_leafCanChangeContract() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(0L);
        ErpContractDO otherContract = effectiveContract();
        otherContract.setId(OTHER_CONTRACT_ID);
        when(contractMapper.selectById(OTHER_CONTRACT_ID)).thenReturn(otherContract);
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, OTHER_CONTRACT_ID, "0101", ITEM_ID)).thenReturn(0L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setContractId(OTHER_CONTRACT_ID);

        boqItemService.updateBoqItem(updateReqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getContractId()).isEqualTo(OTHER_CONTRACT_ID);
    }

    @Test
    void updateBoqItem_selfParent_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setParentId(ITEM_ID);

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PARENT_INVALID.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateBoqItem_measuredItemCannotChangeUnitPrice() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("60"));
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", ITEM_ID)).thenReturn(0L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "600");
        updateReqVO.setId(ITEM_ID);

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_UPDATE_FAIL_MEASURED.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateBoqItem_measuredItemCannotDropQuantityBelowMeasured() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("60"));
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", ITEM_ID)).thenReturn(0L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "50", "500");
        updateReqVO.setId(ITEM_ID);

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_UPDATE_FAIL_MEASURED.getCode());
    }

    @Test
    void updateBoqItem_measuredItemAllowsRemarkOnly() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("60"));
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", ITEM_ID)).thenReturn(0L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setRemark("仅改备注");

        boqItemService.updateBoqItem(updateReqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getNo()).isNull();
        assertThat(captor.getValue().getRemark()).isEqualTo("仅改备注");
    }

    @Test
    void deleteBoqItem_measuredItem_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("60"));

        assertThatThrownBy(() -> boqItemService.deleteBoqItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_DELETE_FAIL_MEASURED.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteBoqItem_referencedByMeasurement_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(measurementItemMapper.selectCountActiveByBoqItemId(ITEM_ID)).thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.deleteBoqItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_DELETE_FAIL_REFERENCED.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteBoqItem_withChildren_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(measurementItemMapper.selectCountActiveByBoqItemId(ITEM_ID)).thenReturn(0L);
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.deleteBoqItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_DELETE_FAIL_CHILDREN.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteBoqItem_success() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(measuredItem("0"));
        when(measurementItemMapper.selectCountActiveByBoqItemId(ITEM_ID)).thenReturn(0L);
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(0L);

        boqItemService.deleteBoqItem(ITEM_ID);

        verify(boqItemMapper).deleteById(ITEM_ID);
        verify(documentEventService).record(eq("BOQ_ITEM"), eq(ITEM_ID), eq("DELETE"),
                eq(BoqItemStatusEnum.ENABLED.getStatus()), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void listByContract_onlyLeafFiltersParentAndDisabled() {
        ErpBoqItemDO parent = item(1L, 0L, BoqItemStatusEnum.ENABLED.getStatus(), "100");
        ErpBoqItemDO enabledChild = item(2L, 1L, BoqItemStatusEnum.ENABLED.getStatus(), "60");
        ErpBoqItemDO disabledChild = item(3L, 1L, BoqItemStatusEnum.DISABLED.getStatus(), "0");
        when(boqItemMapper.selectListByContractId(CONTRACT_ID))
                .thenReturn(List.of(parent, enabledChild, disabledChild));

        List<BoqItemSimpleRespVO> result = boqItemService.getBoqItemListByContract(
                CONTRACT_ID, true, BoqItemStatusEnum.ENABLED.getStatus());

        assertThat(result).extracting(BoqItemSimpleRespVO::getId).containsExactly(2L);
        assertThat(result.get(0).getRemainingQuantity()).isEqualByComparingTo("40.000000");
    }

    @Test
    void validateBoqItemMeasurable_parentWithEnabledChild_throws() {
        ErpBoqItemDO item = item(ITEM_ID, 0L, BoqItemStatusEnum.ENABLED.getStatus(), "0");
        item.setContractId(CONTRACT_ID);
        item.setProjectId(PROJECT_ID);
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(item);
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.validateBoqItemMeasurable(ITEM_ID, CONTRACT_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_LEAF_REQUIRED.getCode());
    }

    // ==================== A/B 料范围对齐 ====================

    @Test
    void resolveEffectiveStockUnit_material_returnsStockUnit() {
        ErpBoqItemDO item = materialItem("m3", "m3");

        assertThat(boqItemService.resolveEffectiveStockUnit(item)).isEqualTo("m3");
    }

    @Test
    void resolveEffectiveStockUnit_materialWithoutStockUnit_throws() {
        ErpBoqItemDO item = materialItem("m3", null);

        assertThatThrownBy(() -> boqItemService.resolveEffectiveStockUnit(item))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_UNIT_REQUIRED.getCode());
    }

    @Test
    void resolveEffectiveStockUnit_workFallsBackToUnit() {
        ErpBoqItemDO item = workItem("m2", null);

        assertThat(boqItemService.resolveEffectiveStockUnit(item)).isEqualTo("m2");
    }

    @Test
    void resolveEffectiveStockUnit_workPrefersStockUnit() {
        ErpBoqItemDO item = workItem("m2", "m");

        assertThat(boqItemService.resolveEffectiveStockUnit(item)).isEqualTo("m");
    }

    @Test
    void resolveEffectiveStockUnit_workWithoutUnit_throws() {
        ErpBoqItemDO item = workItem(" ", null);

        assertThatThrownBy(() -> boqItemService.resolveEffectiveStockUnit(item))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_UNIT_REQUIRED.getCode());
    }

    @Test
    void validateStockItemForOwnerA_workLeaf_allowedWithUnitFallback() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(0L);

        ErpBoqItemDO result = boqItemService.validateStockItemForOwnerA(ITEM_ID, PROJECT_ID);

        assertThat(boqItemService.resolveEffectiveStockUnit(result)).isEqualTo("m2");
    }

    @Test
    void validateStockItemForOwnerA_workWithEnabledChild_throws() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.validateStockItemForOwnerA(ITEM_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_LEAF_REQUIRED.getCode());
    }

    @Test
    void validateStockItemForOwnerA_materialWithoutStockUnit_throws() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(materialItem("m3", null));

        assertThatThrownBy(() -> boqItemService.validateStockItemForOwnerA(ITEM_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_UNIT_REQUIRED.getCode());
    }

    @Test
    void validateStockItemForOwnerA_wrongProject_throws() {
        ErpBoqItemDO item = materialItem("m3", "m3");
        item.setProjectId(999L);
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(item);

        assertThatThrownBy(() -> boqItemService.validateStockItemForOwnerA(ITEM_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PROJECT_INVALID.getCode());
    }

    @Test
    void validateStockItemForOwnerA_disabled_throws() {
        ErpBoqItemDO item = materialItem("m3", "m3");
        item.setStatus(BoqItemStatusEnum.DISABLED.getStatus());
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(item);

        assertThatThrownBy(() -> boqItemService.validateStockItemForOwnerA(ITEM_ID, PROJECT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_DISABLED.getCode());
    }

    @Test
    void validateStockItemForPurchaseB_projectLevelMaterial_allowedWithContract() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(materialItem("m3", "m3"));

        ErpBoqItemDO result = boqItemService.validateStockItemForPurchaseB(
                ITEM_ID, PROJECT_ID, OTHER_CONTRACT_ID);

        assertThat(result.getId()).isEqualTo(ITEM_ID);
    }

    @Test
    void validateStockItemForPurchaseB_workContractMismatch_throws() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(0L);

        assertThatThrownBy(() -> boqItemService.validateStockItemForPurchaseB(
                ITEM_ID, PROJECT_ID, OTHER_CONTRACT_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_INVALID.getCode());
    }

    @Test
    void validateStockItemForPurchaseB_workContractMatch_allowed() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(0L);

        ErpBoqItemDO result = boqItemService.validateStockItemForPurchaseB(ITEM_ID, PROJECT_ID, CONTRACT_ID);

        assertThat(boqItemService.resolveEffectiveStockUnit(result)).isEqualTo("m2");
    }

    @Test
    void validateStockConsumptionItem_ownerB_allowsContractLinkedWork() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));
        when(boqItemMapper.selectCountByParentIdAndStatus(ITEM_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(0L);

        ErpBoqItemDO result = boqItemService.validateStockConsumptionItem(ITEM_ID, PROJECT_ID, "B");

        assertThat(boqItemService.resolveEffectiveStockUnit(result)).isEqualTo("m2");
    }

    @Test
    void validateStockConsumptionItem_invalidOwnerType_throws() {
        assertThatThrownBy(() -> boqItemService.validateStockConsumptionItem(ITEM_ID, PROJECT_ID, "C"))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", STOCK_LEDGER_BOQ_ITEM_INVALID.getCode());
    }

    @Test
    void createBoqItem_referencedWorkParent_enabledChild_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectById(PARENT_ID)).thenReturn(ErpBoqItemDO.builder()
                .id(PARENT_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .itemType(BoqItemTypeEnum.WORK.getType())
                .unit("m2")
                .measuredQuantity(BigDecimal.ZERO)
                .build());
        // 父 WORK 已有采购引用
        when(purchaseOrderItemMapper.selectCountByBoqItemId(PARENT_ID)).thenReturn(1L);
        BoqItemSaveReqVO createReqVO = buildReqVO("HANDMADE001", "0101", "100", "500");
        createReqVO.setParentId(PARENT_ID);

        assertThatThrownBy(() -> boqItemService.createBoqItem(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_REFERENCED.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void updateBoqItem_referencedWorkItemCannotChangeUnit() {
        ErpBoqItemDO oldItem = workItem("m3", null);
        oldItem.setMeasuredQuantity(BigDecimal.ZERO);
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(oldItem);
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(effectiveContract());
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, CONTRACT_ID, "0101", ITEM_ID))
                .thenReturn(0L);
        // WORK 项已有采购入库引用
        when(purchaseInItemMapper.selectCountByBoqItemId(ITEM_ID)).thenReturn(1L);
        BoqItemSaveReqVO updateReqVO = buildReqVO("HANDMADE002", "0101", "100", "500");
        updateReqVO.setId(ITEM_ID);
        updateReqVO.setItemType(BoqItemTypeEnum.WORK.getType());
        updateReqVO.setUnit("m2");

        assertThatThrownBy(() -> boqItemService.updateBoqItem(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_REFERENCED.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    // ==================== 材料清单维护 ====================

    @Test
    void getMaterialItem_workItem_allowed() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));

        BoqItemRespVO respVO = boqItemService.getMaterialItem(ITEM_ID);

        assertThat(respVO).isNotNull();
        assertThat(respVO.getId()).isEqualTo(ITEM_ID);
        assertThat(respVO.getItemType()).isEqualTo(BoqItemTypeEnum.WORK.getType());
    }

    @Test
    void deleteMaterialItem_workItem_throws() {
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(workItem("m2", null));

        assertThatThrownBy(() -> boqItemService.deleteMaterialItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_MATERIAL_ITEM_ONLY.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void createMaterialItem_forcesMaterialFixedFields() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(null);
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, 0L, "M001", null))
                .thenReturn(0L);
        when(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX)).thenReturn("QD20261118000009");
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();

        boqItemService.createMaterialItem(reqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).insert(captor.capture());
        ErpBoqItemDO item = captor.getValue();
        assertThat(item.getItemType()).isEqualTo(BoqItemTypeEnum.MATERIAL.getType());
        assertThat(item.getParentId()).isZero();
        assertThat(item.getContractId()).isZero();
        assertThat(item.getStockUnit()).isEqualTo("m3");
        assertThat(item.getQuantity()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(item.getUnitPrice()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(item.getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        // 未指定来源时项目手工辅材默认 OWNER_EXTRA
        assertThat(item.getMaterialSource()).isEqualTo("OWNER_EXTRA");
    }

    @Test
    void createMaterialItem_contractSource_throws() {
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();
        reqVO.setMaterialSource("CONTRACT");

        assertThatThrownBy(() -> boqItemService.createMaterialItem(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_READONLY.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void createMaterialItem_purchaseSource_throws() {
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();
        reqVO.setMaterialSource("PURCHASE");

        assertThatThrownBy(() -> boqItemService.createMaterialItem(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void createPurchaseMaterialItem_setsPurchaseSource() {
        when(projectService.validateProjectExists(PROJECT_ID)).thenReturn(null);
        when(boqItemMapper.selectCountByProjectIdAndContractIdAndItemCode(PROJECT_ID, 0L, "M001", null))
                .thenReturn(0L);
        when(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX)).thenReturn("QD20261118000010");
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();

        boqItemService.createPurchaseMaterialItem(reqVO);

        ArgumentCaptor<ErpBoqItemDO> captor = ArgumentCaptor.forClass(ErpBoqItemDO.class);
        verify(boqItemMapper).insert(captor.capture());
        assertThat(captor.getValue().getMaterialSource()).isEqualTo("PURCHASE");
        assertThat(captor.getValue().getItemType()).isEqualTo(BoqItemTypeEnum.MATERIAL.getType());
    }

    @Test
    void updateMaterialItem_purchaseSourceChangeBusinessField_throws() {
        ErpBoqItemDO purchaseItem = materialItem("m3", "m3");
        purchaseItem.setMaterialSource("PURCHASE");
        purchaseItem.setCatalogId(88L);
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(purchaseItem);
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();
        reqVO.setId(ITEM_ID);
        reqVO.setItemName("改名后的混凝土");
        reqVO.setMaterialSource("PURCHASE");

        assertThatThrownBy(() -> boqItemService.updateMaterialItem(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateMaterialItem_purchaseSourceChangeImmutableFields_throws() {
        ErpBoqItemDO purchaseItem = materialItem("m3", "m3");
        purchaseItem.setMaterialSource("PURCHASE");
        purchaseItem.setMaterial("304");
        purchaseItem.setGroupName("组1");
        purchaseItem.setRemark("采购订单自动创建");
        purchaseItem.setSort(0);
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(purchaseItem);

        MaterialItemSaveReqVO changeProject = buildMaterialItemReqVO();
        changeProject.setId(ITEM_ID);
        changeProject.setProjectId(999L);
        assertThatThrownBy(() -> boqItemService.updateMaterialItem(changeProject))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());

        MaterialItemSaveReqVO changeMaterial = buildMaterialItemReqVO();
        changeMaterial.setId(ITEM_ID);
        changeMaterial.setMaterial("Q235");
        assertThatThrownBy(() -> boqItemService.updateMaterialItem(changeMaterial))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());

        MaterialItemSaveReqVO changeGroupName = buildMaterialItemReqVO();
        changeGroupName.setId(ITEM_ID);
        changeGroupName.setGroupName("组2");
        assertThatThrownBy(() -> boqItemService.updateMaterialItem(changeGroupName))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());

        MaterialItemSaveReqVO changeRemark = buildMaterialItemReqVO();
        changeRemark.setId(ITEM_ID);
        changeRemark.setRemark("篡改备注");
        assertThatThrownBy(() -> boqItemService.updateMaterialItem(changeRemark))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());

        MaterialItemSaveReqVO changeSort = buildMaterialItemReqVO();
        changeSort.setId(ITEM_ID);
        changeSort.setSort(10);
        assertThatThrownBy(() -> boqItemService.updateMaterialItem(changeSort))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_PURCHASE_STATUS_ONLY.getCode());

        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void updateMaterialItem_contractSource_throws() {
        ErpBoqItemDO contractItem = materialItem("m3", "m3");
        contractItem.setMaterialSource("CONTRACT");
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(contractItem);
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();
        reqVO.setId(ITEM_ID);

        assertThatThrownBy(() -> boqItemService.updateMaterialItem(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_READONLY.getCode());
    }

    @Test
    void updateMaterialItemStatus_contractSource_throws() {
        ErpBoqItemDO contractItem = materialItem("m3", "m3");
        contractItem.setMaterialSource("CONTRACT");
        when(boqItemMapper.selectById(ITEM_ID)).thenReturn(contractItem);

        assertThatThrownBy(() -> boqItemService.updateMaterialItemStatus(
                ITEM_ID, BoqItemStatusEnum.DISABLED.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_CONTRACT_READONLY.getCode());
        verify(boqItemMapper, never()).updateById(any(ErpBoqItemDO.class));
    }

    @Test
    void createMaterialItem_lockedField_throws() {
        MaterialItemSaveReqVO reqVO = buildMaterialItemReqVO();
        reqVO.setParentId(PARENT_ID);

        assertThatThrownBy(() -> boqItemService.createMaterialItem(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_MATERIAL_ITEM_CREATE_LOCKED.getCode());
        verify(boqItemMapper, never()).insert(any(ErpBoqItemDO.class));
    }

    @Test
    void getStockSelectableList_ownerA_includesWorkLeafAndMaterial() {
        ErpBoqItemDO workLeaf = workItem("m2", null);
        workLeaf.setId(11L);
        workLeaf.setParentId(0L);
        ErpBoqItemDO workParent = workItem("m2", null);
        workParent.setId(12L);
        workParent.setParentId(0L);
        ErpBoqItemDO workChild = workItem("m2", null);
        workChild.setId(13L);
        workChild.setParentId(12L);
        ErpBoqItemDO material = materialItem("m3", "m3");
        material.setId(14L);
        material.setParentId(0L);
        when(boqItemMapper.selectListByProjectIdAndStatus(PROJECT_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(List.of(workLeaf, workParent, workChild, material));

        List<BoqItemSimpleRespVO> result = boqItemService.getStockSelectableList(
                PROJECT_ID, null, "A", null);

        assertThat(result).extracting(BoqItemSimpleRespVO::getId).containsExactly(11L, 13L, 14L);
    }

    @Test
    void getStockSelectableList_projectSentinelContract_includesWorkAndFillsStockUnit() {
        ErpBoqItemDO workLeaf = workItem("m2", null);
        workLeaf.setId(11L);
        workLeaf.setParentId(0L);
        ErpBoqItemDO blankUnitWork = workItem("", null);
        blankUnitWork.setId(15L);
        blankUnitWork.setParentId(0L);
        when(boqItemMapper.selectListByProjectIdAndStatus(PROJECT_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(List.of(workLeaf, blankUnitWork));

        List<BoqItemSimpleRespVO> result = boqItemService.getStockSelectableList(
                PROJECT_ID, 0L, "A", null);

        assertThat(result).extracting(BoqItemSimpleRespVO::getId).containsExactly(11L);
        assertThat(result.get(0).getStockUnit()).isEqualTo("m2");
    }

    @Test
    void deleteBoqItem_referencedByDraftStockIn_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(materialItem("m3", "m3"));
        when(measurementItemMapper.selectCountActiveByBoqItemId(ITEM_ID)).thenReturn(0L);
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(0L);
        when(stockInItemMapper.selectCountByBoqItemId(ITEM_ID)).thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.deleteBoqItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_REFERENCED.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteBoqItem_referencedByChangeOrder_throws() {
        when(boqItemMapper.selectByIdForUpdate(ITEM_ID)).thenReturn(materialItem("m3", "m3"));
        when(measurementItemMapper.selectCountActiveByBoqItemId(ITEM_ID)).thenReturn(0L);
        when(boqItemMapper.selectCountByParentId(ITEM_ID)).thenReturn(0L);
        when(changeOrderItemMapper.selectCountByBoqItemId(ITEM_ID)).thenReturn(1L);

        assertThatThrownBy(() -> boqItemService.deleteBoqItem(ITEM_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", BOQ_ITEM_STOCK_REFERENCED.getCode());
        verify(boqItemMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void getStockSelectableList_ownerB_defaultExcludesWork() {
        ErpBoqItemDO workLeaf = workItem("m2", null);
        workLeaf.setId(11L);
        workLeaf.setParentId(0L);
        ErpBoqItemDO material = materialItem("m3", "m3");
        material.setId(14L);
        material.setParentId(0L);
        when(boqItemMapper.selectListByProjectIdAndStatus(PROJECT_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(List.of(workLeaf, material));

        List<BoqItemSimpleRespVO> result = boqItemService.getStockSelectableList(
                PROJECT_ID, null, "B", null);

        assertThat(result).extracting(BoqItemSimpleRespVO::getId).containsExactly(14L);
        verify(stockInItemMapper, never()).selectApprovedOwnerSuppliedInTotals(any());
        verify(stockMapper, never()).selectProjectList(any());
    }

    @Test
    void getStockSelectableList_ownerA_withoutWarehouse_fillsSourceAndProjectTotals() {
        ErpBoqItemDO workLeaf = workItem("m2", null);
        workLeaf.setId(11L);
        workLeaf.setParentId(0L);
        workLeaf.setMaterialSource(null);
        ErpBoqItemDO ownerExtraMaterial = materialItem("m3", "m3");
        ownerExtraMaterial.setId(14L);
        ownerExtraMaterial.setParentId(0L);
        ownerExtraMaterial.setMaterialSource("OWNER_EXTRA");
        ErpBoqItemDO zeroStatMaterial = materialItem("t", "t");
        zeroStatMaterial.setId(15L);
        zeroStatMaterial.setParentId(0L);
        zeroStatMaterial.setMaterialSource("PURCHASE");
        when(boqItemMapper.selectListByProjectIdAndStatus(PROJECT_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(List.of(workLeaf, ownerExtraMaterial, zeroStatMaterial));

        ErpStockInItemMapper.BoqCountStat stat11 = new ErpStockInItemMapper.BoqCountStat();
        stat11.setBoqItemId(11L);
        stat11.setTotalCount(new BigDecimal("25"));
        ErpStockInItemMapper.BoqCountStat stat14 = new ErpStockInItemMapper.BoqCountStat();
        stat14.setBoqItemId(14L);
        stat14.setTotalCount(new BigDecimal("60"));
        when(stockInItemMapper.selectApprovedOwnerSuppliedInTotals(PROJECT_ID))
                .thenReturn(List.of(stat11, stat14));

        // 跨两个现场仓合计 A 料可用库存
        when(stockMapper.selectProjectList(any(ErpProjectStockPageReqVO.class)))
                .thenReturn(List.of(
                        ErpStockDO.builder().boqItemId(11L).count(new BigDecimal("10")).build(),
                        ErpStockDO.builder().boqItemId(11L).count(new BigDecimal("5.5")).build(),
                        ErpStockDO.builder().boqItemId(14L).count(new BigDecimal("40")).build()));

        List<BoqItemSimpleRespVO> result = boqItemService.getStockSelectableList(
                PROJECT_ID, null, "A", null, null);

        ArgumentCaptor<ErpProjectStockPageReqVO> reqCaptor = ArgumentCaptor.forClass(ErpProjectStockPageReqVO.class);
        verify(stockMapper).selectProjectList(reqCaptor.capture());
        assertThat(reqCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(reqCaptor.getValue().getWarehouseId()).isNull();
        assertThat(reqCaptor.getValue().getOwnerType()).isEqualTo("A");
        assertThat(reqCaptor.getValue().getOnlyPositive()).isTrue();

        assertThat(result).hasSize(3);
        BoqItemSimpleRespVO vo11 = result.get(0);
        assertThat(vo11.getMaterialSource()).isEqualTo("CONTRACT");
        assertThat(vo11.getOwnerSuppliedInCount()).isEqualByComparingTo("25");
        assertThat(vo11.getAvailableStockCount()).isEqualByComparingTo("15.5");

        BoqItemSimpleRespVO vo14 = result.get(1);
        assertThat(vo14.getMaterialSource()).isEqualTo("OWNER_EXTRA");
        assertThat(vo14.getOwnerSuppliedInCount()).isEqualByComparingTo("60");
        assertThat(vo14.getAvailableStockCount()).isEqualByComparingTo("40");

        BoqItemSimpleRespVO vo15 = result.get(2);
        assertThat(vo15.getMaterialSource()).isEqualTo("PURCHASE");
        assertThat(vo15.getOwnerSuppliedInCount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(vo15.getAvailableStockCount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getStockSelectableList_ownerA_withWarehouse_filtersStockByWarehouse() {
        Long warehouseId = 88L;
        ErpBoqItemDO workLeaf = workItem("m2", null);
        workLeaf.setId(11L);
        workLeaf.setParentId(0L);
        when(boqItemMapper.selectListByProjectIdAndStatus(PROJECT_ID, BoqItemStatusEnum.ENABLED.getStatus()))
                .thenReturn(List.of(workLeaf));

        ErpStockInItemMapper.BoqCountStat stat11 = new ErpStockInItemMapper.BoqCountStat();
        stat11.setBoqItemId(11L);
        stat11.setTotalCount(new BigDecimal("100"));
        when(stockInItemMapper.selectApprovedOwnerSuppliedInTotals(PROJECT_ID))
                .thenReturn(List.of(stat11));
        when(stockMapper.selectProjectList(any(ErpProjectStockPageReqVO.class)))
                .thenReturn(List.of(ErpStockDO.builder().boqItemId(11L).count(new BigDecimal("12")).build()));

        List<BoqItemSimpleRespVO> result = boqItemService.getStockSelectableList(
                PROJECT_ID, null, "A", null, warehouseId);

        ArgumentCaptor<ErpProjectStockPageReqVO> reqCaptor = ArgumentCaptor.forClass(ErpProjectStockPageReqVO.class);
        verify(stockMapper).selectProjectList(reqCaptor.capture());
        assertThat(reqCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(reqCaptor.getValue().getWarehouseId()).isEqualTo(warehouseId);
        assertThat(reqCaptor.getValue().getOwnerType()).isEqualTo("A");
        assertThat(reqCaptor.getValue().getOnlyPositive()).isTrue();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getMaterialSource()).isEqualTo("CONTRACT");
        assertThat(result.get(0).getOwnerSuppliedInCount()).isEqualByComparingTo("100");
        assertThat(result.get(0).getAvailableStockCount()).isEqualByComparingTo("12");
    }

    private static BoqItemSaveReqVO buildReqVO(String no, String itemCode, String quantity, String unitPrice) {
        BoqItemSaveReqVO reqVO = new BoqItemSaveReqVO();
        reqVO.setNo(no);
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setItemCode(itemCode);
        reqVO.setItemName("土方开挖");
        reqVO.setQuantity(new BigDecimal(quantity));
        reqVO.setUnitPrice(new BigDecimal(unitPrice));
        return reqVO;
    }

    private static ErpBoqItemDO workItem(String unit, String stockUnit) {
        return ErpBoqItemDO.builder()
                .id(ITEM_ID)
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .parentId(0L)
                .itemType(BoqItemTypeEnum.WORK.getType())
                .itemCode("0101")
                .itemName("土方开挖")
                .unit(unit)
                .stockUnit(stockUnit)
                .quantity(new BigDecimal("100"))
                .unitPrice(new BigDecimal("500"))
                .measuredQuantity(BigDecimal.ZERO)
                .status(BoqItemStatusEnum.ENABLED.getStatus())
                .build();
    }

    private static ErpBoqItemDO materialItem(String unit, String stockUnit) {
        return ErpBoqItemDO.builder()
                .id(ITEM_ID)
                .projectId(PROJECT_ID)
                .contractId(0L)
                .parentId(0L)
                .itemType(BoqItemTypeEnum.MATERIAL.getType())
                .itemCode("M001")
                .itemName("C30 混凝土")
                .unit(unit)
                .stockUnit(stockUnit)
                .quantity(BigDecimal.ZERO)
                .unitPrice(BigDecimal.ZERO)
                .measuredQuantity(BigDecimal.ZERO)
                .status(BoqItemStatusEnum.ENABLED.getStatus())
                .build();
    }

    private static MaterialItemSaveReqVO buildMaterialItemReqVO() {
        MaterialItemSaveReqVO reqVO = new MaterialItemSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setItemCode("M001");
        reqVO.setItemName("C30 混凝土");
        reqVO.setUnit("m3");
        return reqVO;
    }

    private static ErpContractDO effectiveContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .name("某某工程业主合同")
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build();
    }

    private static ErpBoqItemDO measuredItem(String measuredQuantity) {
        return ErpBoqItemDO.builder()
                .id(ITEM_ID)
                .no("QD20261118000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .parentId(0L)
                .itemCode("0101")
                .itemName("土方开挖")
                .quantity(new BigDecimal("100"))
                .unitPrice(new BigDecimal("500"))
                .amount(new BigDecimal("50000"))
                .measuredQuantity(new BigDecimal(measuredQuantity))
                .measuredAmount(new BigDecimal(measuredQuantity).multiply(new BigDecimal("500")))
                .status(BoqItemStatusEnum.ENABLED.getStatus())
                .build();
    }

    private static ErpBoqItemDO item(Long id, Long parentId, Integer status, String measuredQuantity) {
        return ErpBoqItemDO.builder()
                .id(id)
                .parentId(parentId)
                .contractId(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .itemCode("CODE-" + id)
                .itemName("清单项" + id)
                .quantity(new BigDecimal("100"))
                .unitPrice(new BigDecimal("500"))
                .measuredQuantity(new BigDecimal(measuredQuantity))
                .status(status)
                .build();
    }

}
