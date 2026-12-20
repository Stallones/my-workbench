package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderWorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngChangeOrderWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngChangeOrderWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkerMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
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

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ALREADY_MEASURED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.CHANGE_ORDER_ITEM_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpEngChangeOrderDO.class);
    }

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
    private ErpEngChangeOrderWorkerMapper changeOrderWorkerMapper;
    @Mock
    private ErpWorkerMapper workerMapper;
    @Mock
    private ErpWorkTypeMapper workTypeMapper;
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
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Mock
    private ErpConfirmUserSupport confirmUserSupport;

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
        when(pricingItemService.resolveForDocument(BOQ_ITEM_ID_ADD, PROJECT_ID, CONTRACT_ID))
                .thenReturn(resolvedPricing(BOQ_ITEM_ID_ADD, true, "100.000000"));
        when(pricingItemService.resolveForDocument(BOQ_ITEM_ID_SUBTRACT, PROJECT_ID, CONTRACT_ID))
                .thenReturn(resolvedPricing(BOQ_ITEM_ID_SUBTRACT, true, "50.000000"));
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
        when(pricingItemService.resolveForDocument(BOQ_ITEM_ID_ADD, PROJECT_ID, CONTRACT_ID))
                .thenReturn(resolvedPricing(BOQ_ITEM_ID_ADD, true, "100.000000"));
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

    @Test
    void createChangeOrder_omittedPricingSourceAndUnit_defaultsToNegotiatedAndXiang() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID)
                .projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus())
                .build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261121000005");
        doAnswer(invocation -> {
            ErpEngChangeOrderDO order = invocation.getArgument(0);
            order.setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        EngChangeOrderItemSaveReqVO omitted = new EngChangeOrderItemSaveReqVO();
        omitted.setDirection(1);
        omitted.setPricingSource(null);
        omitted.setQuantity(new BigDecimal("2"));
        omitted.setItemName("零星封堵");
        omitted.setUnit("  ");
        omitted.setUnitPrice(new BigDecimal("150"));
        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        reqVO.setItems(List.of(omitted));

        changeOrderService.createChangeOrder(reqVO);

        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper).insert(itemCaptor.capture());
        ErpEngChangeOrderItemDO item = itemCaptor.getValue();
        assertThat(item.getPricingSource()).isEqualTo("NEGOTIATED");
        assertThat(item.getUnit()).isEqualTo("项");
        assertThat(item.getBoqItemId()).isNull();
        assertThat(item.getQuotaId()).isNull();
        assertThat(item.getAmount()).isEqualByComparingTo("300.00");
    }

    @Test
    void createChangeOrder_pricingItemContractInAndOut() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261122000099");
        doAnswer(inv -> {
            ((ErpEngChangeOrderDO) inv.getArgument(0)).setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));
        ErpPricingItemDO pricingItem = ErpPricingItemDO.builder()
                .id(801L).scopeType("CONTRACT_IN").specMode("STANDARD")
                .code("DY-0001").name("无缝钢管").material("碳钢").materialGrade("20#")
                .connMethod("电弧焊").dn("15mm").unit("米").unitPrice(new BigDecimal("5.20")).build();
        when(pricingItemService.resolveForDocument(801L, PROJECT_ID, CONTRACT_ID))
                .thenReturn(new ErpPricingItemService.ResolvedPricingItem(
                        pricingItem, true, "BOQ", "20# 电弧焊 15mm"));

        EngChangeOrderSaveReqVO reqVO = changeOrderReq();
        EngChangeOrderItemSaveReqVO item = new EngChangeOrderItemSaveReqVO();
        item.setDirection(1);
        item.setPricingItemId(801L);
        item.setQuantity(new BigDecimal("10"));
        reqVO.setItems(List.of(item));

        changeOrderService.createChangeOrder(reqVO);

        ArgumentCaptor<ErpEngChangeOrderItemDO> itemCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderItemDO.class);
        verify(changeOrderItemMapper).insert(itemCaptor.capture());
        ErpEngChangeOrderItemDO saved = itemCaptor.getValue();
        assertThat(saved.getPricingItemId()).isEqualTo(801L);
        assertThat(saved.getPricingSource()).isEqualTo("BOQ");
        assertThat(saved.getBoqItemId()).isNull();
        assertThat(saved.getQuotaId()).isNull();
        assertThat(saved.getSpec()).isEqualTo("20# 电弧焊 15mm");
        assertThat(saved.getAmount()).isEqualByComparingTo("52.00");
    }

    @Test
    void createDailyVisa_3aZeroAmountWithoutWorkers_andHeaderPriorityOverWorkerSubTable() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261123000001", "BG20261123000002");
        doAnswer(inv -> {
            ((ErpEngChangeOrderDO) inv.getArgument(0)).setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        // 1) 无工人子表且金额留空 -> 3A 默认 0 元，支持直接确认入待计量池
        EngChangeOrderSaveReqVO zeroReq = new EngChangeOrderSaveReqVO();
        zeroReq.setProjectId(PROJECT_ID);
        zeroReq.setContractId(CONTRACT_ID);
        zeroReq.setOccurDate(LocalDate.of(2026, 11, 23));
        zeroReq.setWorkContent("现场配合业主设备移位吊装");
        zeroReq.setWorkerCount(new BigDecimal("2"));
        zeroReq.setWorkHours(new BigDecimal("16"));
        zeroReq.setImageUrls(List.of("https://img.local/visa1.jpg"));

        changeOrderService.createChangeOrder(zeroReq);

        ArgumentCaptor<ErpEngChangeOrderDO> zeroCaptor = ArgumentCaptor.forClass(ErpEngChangeOrderDO.class);
        verify(changeOrderMapper).insert(zeroCaptor.capture());
        ErpEngChangeOrderDO zeroSaved = zeroCaptor.getValue();
        assertThat(zeroSaved.getPeriodYm()).isEqualTo("2026-11");
        assertThat(zeroSaved.getTotalAmount()).isEqualByComparingTo("0.00");
        assertThat(zeroSaved.getWorkerCount()).isEqualByComparingTo("2.00");
        assertThat(zeroSaved.getWorkHours()).isEqualByComparingTo("16.00");
        verify(documentAttachmentService).appendAll(eq(DocumentBizTypeConstants.CHANGE_ORDER), any(),
                argThat(list -> list.size() == 1 && list.get(0).fileUrl().contains("visa1.jpg")));

        // 2) 有工人子表但主表显式填工时/人数/金额 -> 主表计量优先
        when(workerMapper.selectBatchIds(any())).thenReturn(List.of(
                ErpWorkerDO.builder().id(11L).name("张三").workTypeId(1L).build()));
        when(workTypeMapper.selectBatchIds(any())).thenReturn(List.of(
                ErpWorkTypeDO.builder().id(1L).name("管工").build()));
        EngChangeOrderWorkerSaveReqVO workerRow = new EngChangeOrderWorkerSaveReqVO();
        workerRow.setWorkerId(11L);
        workerRow.setWorkHours(new BigDecimal("6"));
        workerRow.setHourlyRate(new BigDecimal("40")); // 子表小计 240

        EngChangeOrderSaveReqVO headerFirstReq = new EngChangeOrderSaveReqVO();
        headerFirstReq.setProjectId(PROJECT_ID);
        headerFirstReq.setContractId(CONTRACT_ID);
        headerFirstReq.setOccurDate(LocalDate.of(2026, 11, 23));
        headerFirstReq.setWorkContent("三车间支架补焊与现场监护");
        headerFirstReq.setWorkerCount(new BigDecimal("3"));
        headerFirstReq.setWorkHours(new BigDecimal("20"));
        headerFirstReq.setTotalAmount(new BigDecimal("1500"));
        headerFirstReq.setWorkers(List.of(workerRow));

        changeOrderService.createChangeOrder(headerFirstReq);

        ArgumentCaptor<ErpEngChangeOrderDO> secondCaptor = ArgumentCaptor.forClass(ErpEngChangeOrderDO.class);
        verify(changeOrderMapper, times(2)).insert(secondCaptor.capture());
        ErpEngChangeOrderDO secondSaved = secondCaptor.getAllValues().get(1);
        assertThat(secondSaved.getWorkerCount()).isEqualByComparingTo("3.00");
        assertThat(secondSaved.getWorkHours()).isEqualByComparingTo("20.00");
        assertThat(secondSaved.getTotalAmount()).isEqualByComparingTo("1500.00");

        ArgumentCaptor<ErpEngChangeOrderWorkerDO> workerCaptor = ArgumentCaptor.forClass(ErpEngChangeOrderWorkerDO.class);
        verify(changeOrderWorkerMapper).insert(workerCaptor.capture());
        assertThat(workerCaptor.getValue().getWorkerName()).isEqualTo("张三");
        assertThat(workerCaptor.getValue().getWorkTypeId()).isEqualTo(1L);
        assertThat(workerCaptor.getValue().getWorkTypeName()).isEqualTo("管工");
        assertThat(workerCaptor.getValue().getAmount()).isEqualByComparingTo("240.00");
    }

    @Test
    void createChangeOrder_negativeTotalAmount_throws() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        EngChangeOrderSaveReqVO reqVO = new EngChangeOrderSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setOccurDate(LocalDate.of(2026, 11, 23));
        reqVO.setWorkContent("现场配合");
        reqVO.setTotalAmount(new BigDecimal("-1"));

        assertThatThrownBy(() -> changeOrderService.createChangeOrder(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", CHANGE_ORDER_ITEM_INVALID.getCode());
        verify(changeOrderMapper, never()).insert(any(ErpEngChangeOrderDO.class));
    }

    @Test
    void createChangeOrder_workerIdentityOverridesSubmittedNameAndSnapshotsSelectedWorkType() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(noRedisDAO.generate(ErpNoRedisDAO.CHANGE_ORDER_NO_PREFIX)).thenReturn("BG20261123000003");
        when(workerMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpWorkerDO.builder().id(11L).name("档案张三").workTypeId(1L).build()));
        when(workTypeMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpWorkTypeDO.builder().id(1L).name("管工").build(),
                ErpWorkTypeDO.builder().id(2L).name("焊工").build()));
        doAnswer(invocation -> {
            ((ErpEngChangeOrderDO) invocation.getArgument(0)).setId(CHANGE_ORDER_ID);
            return 1;
        }).when(changeOrderMapper).insert(any(ErpEngChangeOrderDO.class));

        EngChangeOrderWorkerSaveReqVO workerReq = new EngChangeOrderWorkerSaveReqVO();
        workerReq.setWorkerId(11L);
        workerReq.setWorkerName("错误姓名");
        workerReq.setWorkTypeId(2L);
        workerReq.setWorkTypeName("错误工种");
        workerReq.setWorkHours(new BigDecimal("8"));
        workerReq.setHourlyRate(new BigDecimal("50"));
        EngChangeOrderSaveReqVO reqVO = new EngChangeOrderSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setOccurDate(LocalDate.of(2026, 11, 23));
        reqVO.setWorkContent("现场管道焊接");
        reqVO.setWorkers(List.of(workerReq));

        changeOrderService.createChangeOrder(reqVO);

        ArgumentCaptor<ErpEngChangeOrderWorkerDO> workerCaptor =
                ArgumentCaptor.forClass(ErpEngChangeOrderWorkerDO.class);
        verify(changeOrderWorkerMapper).insert(workerCaptor.capture());
        assertThat(workerCaptor.getValue().getWorkerName()).isEqualTo("档案张三");
        assertThat(workerCaptor.getValue().getWorkTypeId()).isEqualTo(2L);
        assertThat(workerCaptor.getValue().getWorkTypeName()).isEqualTo("焊工");
    }

    @Test
    void getChangeOrderDetail_refreshesWorkerWorkTypeAndConfirmerNames() {
        when(changeOrderMapper.selectById(CHANGE_ORDER_ID)).thenReturn(ErpEngChangeOrderDO.builder()
                .id(CHANGE_ORDER_ID)
                .projectId(PROJECT_ID)
                .status(EngChangeStatusEnum.CONFIRMED.getStatus())
                .confirmUserId(88L)
                .confirmedBy("旧确认人")
                .build());
        when(changeOrderItemMapper.selectListByChangeOrderId(CHANGE_ORDER_ID)).thenReturn(List.of());
        when(documentAttachmentService.listByBiz(any(), any())).thenReturn(List.of());
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(changeOrderWorkerMapper.selectListByChangeOrderId(CHANGE_ORDER_ID)).thenReturn(List.of(
                ErpEngChangeOrderWorkerDO.builder()
                        .id(1L)
                        .workerId(11L)
                        .workerName("旧工人名")
                        .workTypeId(21L)
                        .workTypeName("旧工种名")
                        .build()));
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(11L, "新工人名")));
        when(archiveLookupMapper.selectWorkTypesIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(21L, "新工种名")));
        when(confirmUserSupport.resolveUserNicknameMap(anyCollection())).thenReturn(Map.of(88L, "新确认人"));
        when(confirmUserSupport.resolveDisplayConfirmedBy(88L, "旧确认人", Map.of(88L, "新确认人")))
                .thenReturn("新确认人");

        EngChangeOrderRespVO detail = changeOrderService.getChangeOrderDetail(CHANGE_ORDER_ID);

        assertThat(detail.getConfirmedBy()).isEqualTo("新确认人");
        assertThat(detail.getConfirmUserId()).isEqualTo(88L);
        assertThat(detail.getWorkers()).singleElement().satisfies(worker -> {
            assertThat(worker.getWorkerName()).isEqualTo("新工人名");
            assertThat(worker.getWorkTypeName()).isEqualTo("新工种名");
        });
    }

    @Test
    void getChangeOrderPage_batchesWorkerAndWorkTypeLookupsAcrossOrders() {
        EngChangeOrderPageReqVO reqVO = new EngChangeOrderPageReqVO();
        ErpEngChangeOrderDO firstOrder = ErpEngChangeOrderDO.builder()
                .id(401L)
                .projectId(PROJECT_ID)
                .status(EngChangeStatusEnum.DRAFT.getStatus())
                .build();
        ErpEngChangeOrderDO secondOrder = ErpEngChangeOrderDO.builder()
                .id(402L)
                .projectId(PROJECT_ID)
                .status(EngChangeStatusEnum.DRAFT.getStatus())
                .build();
        when(changeOrderMapper.selectPage(reqVO)).thenReturn(new PageResult<>(
                List.of(firstOrder, secondOrder), 2L));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of());
        when(changeOrderWorkerMapper.selectListByChangeOrderIds(anyCollection())).thenReturn(List.of(
                ErpEngChangeOrderWorkerDO.builder()
                        .id(1L).changeOrderId(401L).workerId(11L).workTypeId(21L).build(),
                ErpEngChangeOrderWorkerDO.builder()
                        .id(2L).changeOrderId(402L).workerId(12L).workTypeId(22L).build()));
        when(archiveLookupMapper.selectWorkersIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(11L, "工人甲"), archiveRow(12L, "工人乙")));
        when(archiveLookupMapper.selectWorkTypesIncludingDeleted(anyCollection())).thenReturn(List.of(
                archiveRow(21L, "工种甲"), archiveRow(22L, "工种乙")));

        PageResult<EngChangeOrderRespVO> result = changeOrderService.getChangeOrderPage(reqVO);

        assertThat(result.getList()).hasSize(2);
        verify(archiveLookupMapper, times(1)).selectWorkersIncludingDeleted(anyCollection());
        verify(archiveLookupMapper, times(1)).selectWorkTypesIncludingDeleted(anyCollection());
    }

    @Test
    void confirmAndUnconfirmChangeOrder_writeAndClearConfirmUserId() {
        when(changeOrderMapper.selectByIdForUpdate(CHANGE_ORDER_ID)).thenReturn(ErpEngChangeOrderDO.builder()
                .id(CHANGE_ORDER_ID)
                .status(EngChangeStatusEnum.DRAFT.getStatus())
                .workContent("现场签证")
                .build());
        when(changeOrderItemMapper.selectListByChangeOrderId(CHANGE_ORDER_ID)).thenReturn(List.of());
        when(confirmUserSupport.currentStamp()).thenReturn(new ErpConfirmUserSupport.ConfirmStamp(
                88L, "确认人", LocalDateTime.of(2026, 12, 17, 9, 30)));
        when(changeOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        changeOrderService.confirmChangeOrder(CHANGE_ORDER_ID);

        ArgumentCaptor<LambdaUpdateWrapper<ErpEngChangeOrderDO>> updateCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(changeOrderMapper).update(isNull(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet())
                .contains("confirm_user_id")
                .contains("confirm_time")
                .contains("confirmed_by");

        when(changeOrderMapper.selectByIdForUpdate(CHANGE_ORDER_ID)).thenReturn(ErpEngChangeOrderDO.builder()
                .id(CHANGE_ORDER_ID)
                .status(EngChangeStatusEnum.CONFIRMED.getStatus())
                .confirmUserId(88L)
                .build());
        changeOrderService.unconfirmChangeOrder(CHANGE_ORDER_ID);

        ArgumentCaptor<LambdaUpdateWrapper<ErpEngChangeOrderDO>> unconfirmCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(changeOrderMapper, times(2)).update(isNull(), unconfirmCaptor.capture());
        assertThat(unconfirmCaptor.getValue().getSqlSet()).contains("confirm_user_id");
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

    private static EngChangeOrderItemSaveReqVO changeOrderItem(Long pricingItemId, int direction,
                                                               String quantity) {
        EngChangeOrderItemSaveReqVO item = new EngChangeOrderItemSaveReqVO();
        item.setDirection(direction);
        item.setPricingSource("BOQ");
        item.setPricingItemId(pricingItemId);
        item.setQuantity(new BigDecimal(quantity));
        return item;
    }

    private static ErpPricingItemService.ResolvedPricingItem resolvedPricing(
            Long id, boolean contractIn, String unitPrice) {
        ErpPricingItemDO pricingItem = ErpPricingItemDO.builder()
                .id(id)
                .scopeType(contractIn ? "CONTRACT_IN" : "CONTRACT_OUT")
                .code("QD-" + id)
                .name("清单项-" + id)
                .description("DN100")
                .material("碳钢")
                .unit("m")
                .unitPrice(new BigDecimal(unitPrice))
                .build();
        return new ErpPricingItemService.ResolvedPricingItem(
                pricingItem, contractIn, contractIn ? "BOQ" : "QUOTA", "DN100");
    }

    private static ErpArchiveLookupMapper.ArchiveNameRow archiveRow(Long id, String name) {
        ErpArchiveLookupMapper.ArchiveNameRow row = new ErpArchiveLookupMapper.ArchiveNameRow();
        row.setId(id);
        row.setName(name);
        return row;
    }

}
