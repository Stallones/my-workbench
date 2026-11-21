package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngQuotaMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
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
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ALREADY_MEASURED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ITEM_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpEngChangeOrderServiceImpl} 的单元测试
 *
 * 覆盖：正负变更行带符号金额与主单合计、已导入计量单禁止反确认。
 */
@ExtendWith(MockitoExtension.class)
class ErpEngChangeOrderServiceImplTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long CONTRACT_ID = 200L;
    private static final Long BOQ_ITEM_ID_ADD = 301L;
    private static final Long BOQ_ITEM_ID_SUBTRACT = 302L;
    private static final Long CHANGE_ORDER_ID = 400L;

    @Mock
    private ErpEngChangeOrderMapper changeOrderMapper;
    @Mock
    private ErpEngChangeOrderItemMapper changeOrderItemMapper;
    @Mock
    private ErpEngQuotaMapper quotaMapper;
    @Mock
    private ErpFinAttachmentMapper attachmentMapper;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpEngChangeOrderServiceImpl changeOrderService;

    @Test
    void createChangeOrder_signedAmountsAndTotal() {
        // 合同为该项目下已生效业主合同
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID_ADD, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem(BOQ_ITEM_ID_ADD, "100.000000"));
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID_SUBTRACT, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem(BOQ_ITEM_ID_SUBTRACT, "50.000000"));
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261121000001");
        doAnswer(invocation -> {
            ErpEngChangeOrderDO order = invocation.getArgument(0);
            order.setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        Long id = changeOrderService.createChangeOrder(changeOrderReq());

        assertThat(id).isEqualTo(CHANGE_ORDER_ID);
        // 主单净额 = 2.5 × 100 - 1 × 50 = 200.00
        ArgumentCaptor<ErpEngChangeOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderDO.class);
        verify(changeOrderMapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getStatus()).isEqualTo(EngChangeStatusEnum.DRAFT.getStatus());
        assertThat(orderCaptor.getValue().getTotalAmount()).isEqualByComparingTo("200.00");
        // 明细行金额带方向符号
        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper, times(2)).insert(itemCaptor.capture());
        List<ErpEngChangeOrderItemDO> items = itemCaptor.getAllValues();
        assertThat(items.get(0).getDirection()).isEqualTo(1);
        assertThat(items.get(0).getAmount()).isEqualByComparingTo("250.00");
        assertThat(items.get(1).getDirection()).isEqualTo(-1);
        assertThat(items.get(1).getAmount()).isEqualByComparingTo("-50.00");
    }

    @Test
    void createChangeOrder_unitPriceOverrideAndManualQuotaLine() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(boqItemService.validateBoqItemMeasurable(BOQ_ITEM_ID_ADD, CONTRACT_ID, PROJECT_ID))
                .thenReturn(boqItem(BOQ_ITEM_ID_ADD, "100.000000"));
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261121000002");
        doAnswer(invocation -> {
            ErpEngChangeOrderDO order = invocation.getArgument(0);
            order.setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        // BOQ 行填写协商单价覆盖清单快照价；QUOTA 行不关联定额，手工录入名称与单价
        EngChangeOrderItemSaveReqVO boqLine = changeOrderItem(BOQ_ITEM_ID_ADD, 1, "2");
        boqLine.setUnitPrice(new BigDecimal("120.00"));
        EngChangeOrderItemSaveReqVO manualLine = new EngChangeOrderItemSaveReqVO();
        manualLine.setDirection(-1);
        manualLine.setPricingSource("QUOTA");
        manualLine.setQuantity(new BigDecimal("1.5"));
        manualLine.setItemCode("DE-MANUAL");
        manualLine.setItemName("现场清理");
        manualLine.setUnit("项");
        manualLine.setUnitPrice(new BigDecimal("80"));
        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        reqVO.setItems(List.of(boqLine, manualLine));

        changeOrderService.createChangeOrder(reqVO);

        // 主单净额 = 2 × 120 - 1.5 × 80 = 120.00
        ArgumentCaptor<ErpEngChangeOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderDO.class);
        verify(changeOrderMapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getTotalAmount()).isEqualByComparingTo("120.00");
        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper, times(2)).insert(itemCaptor.capture());
        List<ErpEngChangeOrderItemDO> items = itemCaptor.getAllValues();
        assertThat(items.get(0).getUnitPrice()).isEqualByComparingTo("120.00");
        assertThat(items.get(0).getAmount()).isEqualByComparingTo("240.00");
        assertThat(items.get(1).getQuotaId()).isNull();
        assertThat(items.get(1).getItemName()).isEqualTo("现场清理");
        assertThat(items.get(1).getAmount()).isEqualByComparingTo("-120.00");
    }

    @Test
    void createChangeOrder_negotiatedLineWithoutBoqOrQuota() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261121000003");
        doAnswer(invocation -> {
            ErpEngChangeOrderDO order = invocation.getArgument(0);
            order.setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        EngChangeOrderItemSaveReqVO negotiated = new EngChangeOrderItemSaveReqVO();
        negotiated.setDirection(1);
        negotiated.setPricingSource("NEGOTIATED");
        negotiated.setQuantity(new BigDecimal("1"));
        negotiated.setItemName("管道穿墙洞口封堵");
        negotiated.setUnit("项");
        negotiated.setUnitPrice(new BigDecimal("3000"));
        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        reqVO.setItems(List.of(negotiated));

        changeOrderService.createChangeOrder(reqVO);

        ArgumentCaptor<ErpEngChangeOrderDO> orderCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderDO.class);
        verify(changeOrderMapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getTotalAmount()).isEqualByComparingTo("3000.00");
        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper).insert(itemCaptor.capture());
        ErpEngChangeOrderItemDO item = itemCaptor.getValue();
        assertThat(item.getPricingSource()).isEqualTo("NEGOTIATED");
        assertThat(item.getBoqItemId()).isNull();
        assertThat(item.getQuotaId()).isNull();
        assertThat(item.getItemCode()).isEmpty();
        assertThat(item.getItemName()).isEqualTo("管道穿墙洞口封堵");
        assertThat(item.getUnit()).isEqualTo("项");
        assertThat(item.getAmount()).isEqualByComparingTo("3000.00");
    }

    @Test
    void createChangeOrder_negotiatedWithBoqItemId_ignoresReference() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261121000004");
        doAnswer(invocation -> {
            ErpEngChangeOrderDO order = invocation.getArgument(0);
            order.setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        EngChangeOrderItemSaveReqVO negotiated = new EngChangeOrderItemSaveReqVO();
        negotiated.setDirection(1);
        negotiated.setPricingSource("NEGOTIATED");
        negotiated.setBoqItemId(BOQ_ITEM_ID_ADD);
        negotiated.setQuotaId(77L);
        negotiated.setQuantity(new BigDecimal("1"));
        negotiated.setItemName("零星抢修包干");
        negotiated.setUnit("项");
        negotiated.setUnitPrice(new BigDecimal("5000"));
        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        reqVO.setItems(List.of(negotiated));

        changeOrderService.createChangeOrder(reqVO);

        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper).insert(itemCaptor.capture());
        assertThat(itemCaptor.getValue().getBoqItemId()).isNull();
        assertThat(itemCaptor.getValue().getQuotaId()).isNull();
    }

    @Test
    void createChangeOrder_negotiatedWithoutName_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        EngChangeOrderItemSaveReqVO negotiated = new EngChangeOrderItemSaveReqVO();
        negotiated.setDirection(1);
        negotiated.setPricingSource("NEGOTIATED");
        negotiated.setQuantity(new BigDecimal("1"));
        negotiated.setUnitPrice(new BigDecimal("100"));
        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        reqVO.setItems(List.of(negotiated));

        assertThatThrownBy(() -> changeOrderService.createChangeOrder(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        CHANGE_ORDER_ITEM_INVALID.getCode());
        verify(changeOrderMapper, never()).insert(any(ErpEngChangeOrderDO.class));
    }

    @Test
    void unconfirmChangeOrder_alreadyMeasured_throws() {
        when(changeOrderMapper.selectByIdForUpdate(CHANGE_ORDER_ID)).thenReturn(
                ErpEngChangeOrderDO.builder()
                        .id(CHANGE_ORDER_ID)
                        .status(EngChangeStatusEnum.CONFIRMED.getStatus())
                        .measurementId(900L)
                        .build());

        assertThatThrownBy(() -> changeOrderService.unconfirmChangeOrder(CHANGE_ORDER_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", CHANGE_ORDER_ALREADY_MEASURED.getCode());
        verify(changeOrderMapper, never()).update(any(), any());
    }

    private static EngChangeOrderSaveReqVO changeOrderReq() {
        EngChangeOrderSaveReqVO reqVO = new EngChangeOrderSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setChangeType("SITE_VISA");
        reqVO.setTitle("新增设备基础");
        reqVO.setOccurDate(LocalDate.of(2026, 11, 20));
        reqVO.setPeriodYm("2026-11");
        reqVO.setItems(List.of(
                changeOrderItem(BOQ_ITEM_ID_ADD, 1, "2.5"),
                changeOrderItem(BOQ_ITEM_ID_SUBTRACT, -1, "1")));
        return reqVO;
    }

    private static EngChangeOrderItemSaveReqVO changeOrderItem(Long boqItemId, int direction,
                                                               String quantity) {
        EngChangeOrderItemSaveReqVO item = new EngChangeOrderItemSaveReqVO();
        item.setDirection(direction);
        item.setPricingSource("BOQ");
        item.setBoqItemId(boqItemId);
        item.setQuantity(new BigDecimal(quantity));
        return item;
    }

    private static ErpBoqItemDO boqItem(Long id, String unitPrice) {
        return ErpBoqItemDO.builder()
                .id(id)
                .itemCode("QD-" + id)
                .itemName("清单项-" + id)
                .spec("DN100")
                .material("碳钢")
                .unit("m")
                .unitPrice(new BigDecimal(unitPrice))
                .build();
    }

}
