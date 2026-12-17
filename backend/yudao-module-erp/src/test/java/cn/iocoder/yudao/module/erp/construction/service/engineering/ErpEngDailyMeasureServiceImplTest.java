package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngDailyMeasureItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpPricingItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngDailyMeasureItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.engineering.ErpEngDailyMeasureMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngDailyMeasureStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.common.ErpConfirmUserSupport;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockItemSourceEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockPostCmd;
import cn.iocoder.yudao.module.erp.service.stock.bo.ErpStockReverseCmd;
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

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.DAILY_MEASURE_ALREADY_MEASURED;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.DAILY_MEASURE_STOCK_INSUFFICIENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpEngDailyMeasureServiceImpl} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpEngDailyMeasureServiceImplTest {

    private static final Long PROJECT_ID = 100L;
    private static final Long CONTRACT_ID = 200L;
    private static final Long WAREHOUSE_ID = 300L;
    private static final Long PRICING_IN_ID = 401L;
    private static final Long PRICING_OUT_ID = 402L;
    private static final Long DAILY_MEASURE_ID = 500L;
    private static final LocalDateTime CONFIRM_TIME = LocalDateTime.of(2026, 11, 11, 9, 30);

    @Mock
    private ErpEngDailyMeasureMapper dailyMeasureMapper;
    @Mock
    private ErpEngDailyMeasureItemMapper dailyMeasureItemMapper;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpStockMapper stockMapper;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpConfirmUserSupport confirmUserSupport;

    @InjectMocks
    private ErpEngDailyMeasureServiceImpl dailyMeasureService;

    @Test
    void createAndConfirm_newInstallDeductsOwnerStock140_andFlexibleDemolitionSkipsStock() {
        stubContractAndWarehouse();
        when(noRedisDAO.generate(ErpNoRedisDAO.DAILY_MEASURE_NO_PREFIX)).thenReturn("DJ20261123000001");
        ErpPricingItemDO pipeIn = ErpPricingItemDO.builder()
                .id(PRICING_IN_ID).scopeType("CONTRACT_IN").specMode("STANDARD").boqItemId(1001L)
                .code("DY-0001").category("LOW_PRESSURE_PIPE").name("无缝钢管")
                .material("碳钢").materialGrade("20#").connMethod("电弧焊").dn("100mm")
                .unit("米").unitPrice(new BigDecimal("40.00")).status(CommonStatusEnum.ENABLE.getStatus()).build();
        ErpPricingItemDO valveOut = ErpPricingItemDO.builder()
                .id(PRICING_OUT_ID).scopeType("CONTRACT_OUT").specMode("STANDARD")
                .code("JJ-0001").category("LOW_PRESSURE_VALVE").name("闸阀")
                .material("不锈钢").materialGrade("304").connMethod("法兰连接").dn("100mm")
                .unit("个").unitPrice(new BigDecimal("200.00")).status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(pricingItemService.validatePricingItemUsable(PRICING_IN_ID, PROJECT_ID, null)).thenReturn(pipeIn);
        when(pricingItemService.validatePricingItemUsable(PRICING_OUT_ID, PROJECT_ID, null)).thenReturn(valveOut);
        when(stockMapper.selectByItemKeyAndWarehouseIdAndOwnerType("PRICING", PRICING_IN_ID, WAREHOUSE_ID, "A"))
                .thenReturn(ErpStockDO.builder().id(1L).count(new BigDecimal("25")).build());

        doAnswer(inv -> {
            ((ErpEngDailyMeasureDO) inv.getArgument(0)).setId(DAILY_MEASURE_ID);
            return 1;
        }).when(dailyMeasureMapper).insert(any(ErpEngDailyMeasureDO.class));
        final long[] itemSeq = {10L};
        doAnswer(inv -> {
            ((ErpEngDailyMeasureItemDO) inv.getArgument(0)).setId(++itemSeq[0]);
            return 1;
        }).when(dailyMeasureItemMapper).insert(any(ErpEngDailyMeasureItemDO.class));

        EngDailyMeasureItemSaveReqVO installItem = new EngDailyMeasureItemSaveReqVO();
        installItem.setWorkCategory("NEW_INSTALL");
        installItem.setPricingItemId(PRICING_IN_ID);
        installItem.setQuantity(new BigDecimal("10"));

        // 清单拆除默认 0.5 倍率（不传 priceFactor -> 0.5 * 200 = 100）
        EngDailyMeasureItemSaveReqVO demoPricingItem = new EngDailyMeasureItemSaveReqVO();
        demoPricingItem.setWorkCategory("DEMOLITION");
        demoPricingItem.setSourceMode("PRICING");
        demoPricingItem.setPricingItemId(PRICING_OUT_ID);
        demoPricingItem.setQuantity(new BigDecimal("2"));

        // 非标拆除自填口径与价格
        EngDailyMeasureItemSaveReqVO demoCustomItem = new EngDailyMeasureItemSaveReqVO();
        demoCustomItem.setWorkCategory("DEMOLITION");
        demoCustomItem.setSourceMode("CUSTOM");
        demoCustomItem.setItemName("旧架空管线高空拆改");
        demoCustomItem.setSpec("DN150 老旧保温层");
        demoCustomItem.setUnit("处");
        demoCustomItem.setQuantity(new BigDecimal("3"));
        demoCustomItem.setUnitPrice(new BigDecimal("150.00"));

        EngDailyMeasureSaveReqVO reqVO = new EngDailyMeasureSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setMeasureDate(LocalDate.of(2026, 11, 23));
        reqVO.setItems(List.of(installItem, demoPricingItem, demoCustomItem));

        Long createdId = dailyMeasureService.createDailyMeasure(reqVO);
        assertThat(createdId).isEqualTo(DAILY_MEASURE_ID);

        ArgumentCaptor<ErpEngDailyMeasureDO> headerCaptor = ArgumentCaptor.forClass(ErpEngDailyMeasureDO.class);
        verify(dailyMeasureMapper).insert(headerCaptor.capture());
        // 装新 10*40=400; 拆除 2*100 + 3*150 = 650; 合计 1050
        assertThat(headerCaptor.getValue().getNewInstallAmount()).isEqualByComparingTo("400.00");
        assertThat(headerCaptor.getValue().getDemolitionAmount()).isEqualByComparingTo("650.00");
        assertThat(headerCaptor.getValue().getTotalAmount()).isEqualByComparingTo("1050.00");

        ArgumentCaptor<ErpEngDailyMeasureItemDO> itemCaptor = ArgumentCaptor.forClass(ErpEngDailyMeasureItemDO.class);
        verify(dailyMeasureItemMapper, times(3)).insert(itemCaptor.capture());
        List<ErpEngDailyMeasureItemDO> savedItems = itemCaptor.getAllValues();
        assertThat(savedItems.get(1).getPriceFactor()).isEqualByComparingTo("0.5");
        assertThat(savedItems.get(1).getUnitPrice()).isEqualByComparingTo("100.00");
        assertThat(savedItems.get(2).getSourceMode()).isEqualTo("CUSTOM");
        assertThat(savedItems.get(2).getPricingItemId()).isNull();

        // 确认时仅对 NEW_INSTALL 实时扣减甲供库存 (bizType=140)
        ErpEngDailyMeasureDO draftOrder = ErpEngDailyMeasureDO.builder()
                .id(DAILY_MEASURE_ID).no("DJ20261123000001")
                .projectId(PROJECT_ID).contractId(CONTRACT_ID).warehouseId(WAREHOUSE_ID)
                .status(EngDailyMeasureStatusEnum.DRAFT.getStatus())
                .build();
        when(dailyMeasureMapper.selectByIdForUpdate(DAILY_MEASURE_ID)).thenReturn(draftOrder);
        when(dailyMeasureItemMapper.selectListByDailyMeasureId(DAILY_MEASURE_ID)).thenReturn(savedItems);
        when(confirmUserSupport.currentStamp())
                .thenReturn(new ErpConfirmUserSupport.ConfirmStamp(902L, "王五", CONFIRM_TIME));

        dailyMeasureService.confirmDailyMeasure(DAILY_MEASURE_ID);

        assertThat(draftOrder.getConfirmUserId()).isEqualTo(902L);
        assertThat(draftOrder.getConfirmedBy()).isEqualTo("王五");
        assertThat(draftOrder.getConfirmTime()).isEqualTo(CONFIRM_TIME);

        ArgumentCaptor<ErpStockPostCmd> postCaptor = ArgumentCaptor.forClass(ErpStockPostCmd.class);
        verify(stockLedgerService).post(postCaptor.capture());
        ErpStockPostCmd postCmd = postCaptor.getValue();
        assertThat(postCmd.getDirection()).isEqualTo("OUT");
        assertThat(postCmd.getSourceType()).isEqualTo(ErpStockSourceTypeEnum.DAILY_MEASURE.getType());
        assertThat(postCmd.getBizType()).isEqualTo(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME.getType());
        assertThat(postCmd.getOwnerType()).isEqualTo("A");
        assertThat(postCmd.getItems()).hasSize(1);
        assertThat(postCmd.getItems().get(0).getItemSource()).isEqualTo(ErpStockItemSourceEnum.PRICING.getSource());
        assertThat(postCmd.getItems().get(0).getItemId()).isEqualTo(PRICING_IN_ID);
        assertThat(postCmd.getItems().get(0).getQuantity()).isEqualByComparingTo("10");

        // 作废已确认单：红冲 141 回库
        draftOrder.setStatus(EngDailyMeasureStatusEnum.CONFIRMED.getStatus());
        draftOrder.setStockPostingVersion(1);
        dailyMeasureService.voidDailyMeasure(DAILY_MEASURE_ID);

        ArgumentCaptor<ErpStockReverseCmd> reverseCaptor = ArgumentCaptor.forClass(ErpStockReverseCmd.class);
        verify(stockLedgerService).reverse(reverseCaptor.capture());
        assertThat(reverseCaptor.getValue().getOriginalBizType())
                .isEqualTo(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME.getType());
        assertThat(reverseCaptor.getValue().getReverseBizType())
                .isEqualTo(ErpStockRecordBizTypeEnum.DAILY_MEASURE_CONSUME_CANCEL.getType());
        assertThat(reverseCaptor.getValue().getPostingVersion()).isEqualTo(1);
    }

    @Test
    void getDailyMeasureDetail_resolvesLatestConfirmUserNickname() {
        ErpEngDailyMeasureDO order = ErpEngDailyMeasureDO.builder()
                .id(DAILY_MEASURE_ID)
                .no("DJ20261123000001")
                .projectId(PROJECT_ID)
                .contractId(CONTRACT_ID)
                .warehouseId(WAREHOUSE_ID)
                .status(EngDailyMeasureStatusEnum.CONFIRMED.getStatus())
                .confirmUserId(902L)
                .confirmedBy("旧昵称")
                .build();
        when(dailyMeasureMapper.selectById(DAILY_MEASURE_ID)).thenReturn(order);
        when(projectService.getProjectList(any())).thenReturn(List.of());
        when(contractMapper.selectBatchIds(any())).thenReturn(List.of());
        when(warehouseService.getWarehouseMap(any())).thenReturn(Map.of());
        when(dailyMeasureItemMapper.selectListByDailyMeasureIds(any())).thenReturn(List.of());
        when(confirmUserSupport.resolveUserNicknameMap(any()))
                .thenReturn(Map.of(902L, "新昵称"));
        when(confirmUserSupport.resolveDisplayConfirmedBy(902L, "旧昵称", Map.of(902L, "新昵称")))
                .thenReturn("新昵称");

        EngDailyMeasureRespVO result = dailyMeasureService.getDailyMeasureDetail(DAILY_MEASURE_ID);

        assertThat(result.getConfirmUserId()).isEqualTo(902L);
        assertThat(result.getConfirmedBy()).isEqualTo("新昵称");
    }

    @Test
    void createDailyMeasure_stockInsufficient_throws() {
        stubContractAndWarehouse();
        ErpPricingItemDO pipeIn = ErpPricingItemDO.builder()
                .id(PRICING_IN_ID).name("无缝钢管").unit("米").unitPrice(new BigDecimal("40")).build();
        when(pricingItemService.validatePricingItemUsable(PRICING_IN_ID, PROJECT_ID, null)).thenReturn(pipeIn);
        when(stockMapper.selectByItemKeyAndWarehouseIdAndOwnerType("PRICING", PRICING_IN_ID, WAREHOUSE_ID, "A"))
                .thenReturn(ErpStockDO.builder().id(1L).count(new BigDecimal("5")).build());

        EngDailyMeasureItemSaveReqVO installItem = new EngDailyMeasureItemSaveReqVO();
        installItem.setWorkCategory("NEW_INSTALL");
        installItem.setPricingItemId(PRICING_IN_ID);
        installItem.setQuantity(new BigDecimal("10"));

        EngDailyMeasureSaveReqVO reqVO = new EngDailyMeasureSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setContractId(CONTRACT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setMeasureDate(LocalDate.of(2026, 11, 23));
        reqVO.setItems(List.of(installItem));

        assertThatThrownBy(() -> dailyMeasureService.createDailyMeasure(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", DAILY_MEASURE_STOCK_INSUFFICIENT.getCode());
    }

    @Test
    void voidOrUnconfirm_measuredDailyMeasure_forbidden() {
        when(dailyMeasureMapper.selectByIdForUpdate(DAILY_MEASURE_ID)).thenReturn(ErpEngDailyMeasureDO.builder()
                .id(DAILY_MEASURE_ID).status(EngDailyMeasureStatusEnum.CONFIRMED.getStatus())
                .measurementId(999L).build());

        assertThatThrownBy(() -> dailyMeasureService.voidDailyMeasure(DAILY_MEASURE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", DAILY_MEASURE_ALREADY_MEASURED.getCode());
        assertThatThrownBy(() -> dailyMeasureService.unconfirmDailyMeasure(DAILY_MEASURE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", DAILY_MEASURE_ALREADY_MEASURED.getCode());
        verify(stockLedgerService, never()).reverse(any());
    }

    private void stubContractAndWarehouse() {
        when(contractMapper.selectById(CONTRACT_ID)).thenReturn(ErpContractDO.builder()
                .id(CONTRACT_ID).projectId(PROJECT_ID)
                .contractType(ContractTypeEnum.OWNER.getType())
                .status(ContractStatusEnum.EFFECTIVE.getStatus()).build());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(ErpProjectWarehouseDO.builder().id(1L).projectId(PROJECT_ID).warehouseId(WAREHOUSE_ID).build());
    }

}
