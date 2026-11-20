package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpEngineeringConsumptionMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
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
        assertThat(item.getAmount()).isEqualByComparingTo("50000.000000");
        assertThat(item.getMeasuredQuantity()).isEqualByComparingTo("0.000000");
        verify(documentEventService).record(eq("BOQ_ITEM"), eq(item.getId()), eq("CREATE"),
                isNull(), eq(BoqItemStatusEnum.ENABLED.getStatus()), isNull(), isNull(), isNull());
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

    private static ErpContractDO effectiveContract() {
        return ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .name("某某工程业主合同")
                .contractType(ContractTypeEnum.OWNER.getType())
                .partyType(ContractPartyTypeEnum.CUSTOMER.getPartyType())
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
