package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Group E：机械台班与工程计量/变更签证 MCP 工具单元测试
 */
@ExtendWith(MockitoExtension.class)
class MachineAndEngineeringToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private ErpEngDailyMeasureService dailyMeasureService;
    @Mock
    private ErpEngChangeOrderService changeOrderService;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;
    @Mock
    private ErpConstructionLogService constructionLogService;

    private MachineAndEngineeringTool tool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        tool = new MachineAndEngineeringTool(
                machineShiftService,
                machineShiftMapper,
                machineService,
                dailyMeasureService,
                changeOrderService,
                pricingItemService,
                contractMapper,
                projectWarehouseMapper,
                memoryService,
                mediaIngestService,
                idempotencyService,
                constructionLogService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void batchRecordMachineShifts_autoFillsRateAndCreatesDraft() {
        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        MachineRespVO machine = new MachineRespVO();
        machine.setId(201L);
        machine.setDefaultDailyRate(new BigDecimal("1200.00"));
        when(machineService.getMachine(201L)).thenReturn(machine);

        ErpMachineShiftDO existing = new ErpMachineShiftDO();
        existing.setShiftDays(new BigDecimal("0.5"));
        when(machineShiftMapper.selectListByMachineAndDate(201L, LocalDate.of(2026, 11, 27)))
                .thenReturn(List.of(existing));

        when(machineShiftService.batchCreateShifts(anyList())).thenReturn(List.of(7001L));
        MachineShiftRespVO firstResp = new MachineShiftRespVO();
        firstResp.setId(7001L);
        firstResp.setNo("TB20261127001");
        firstResp.setStatus(0);
        when(machineShiftService.getShift(7001L)).thenReturn(firstResp);

        McpToolResult result = tool.erpBatchRecordMachineShifts(
                1024L,
                "2026-11-27",
                List.of(MachineAndEngineeringTool.MachineShiftLineItem.builder()
                        .machineId(201L)
                        .shiftDays(new BigDecimal("0.5"))
                        .operatorName("张师傅")
                        .workContent("厂房吊装")
                        .build()),
                "idem-ms-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.MACHINE_SHIFT);
        assertThat(result.getBizRef().getBizId()).isEqualTo(7001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("TB20261127001");
        assertThat(result.getWarnings()).isEmpty();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MachineShiftSaveReqVO>> captor = ArgumentCaptor.forClass(List.class);
        verify(machineShiftService).batchCreateShifts(captor.capture());
        assertThat(captor.getValue().get(0).getDailyRate()).isEqualByComparingTo("1200.00");
        assertThat(captor.getValue().get(0).getProjectId()).isEqualTo(1024L);

        // 严禁自动确认台班
        verify(machineShiftService, never()).confirmShifts(anyList());
    }

    @Test
    void batchRecordMachineShifts_overtimeWithoutConfirm_returnsValidationErrorWithDetails() {
        ErpMachineShiftDO existing = new ErpMachineShiftDO();
        existing.setShiftDays(new BigDecimal("0.5"));
        when(machineShiftMapper.selectListByMachineAndDate(201L, LocalDate.of(2026, 11, 27)))
                .thenReturn(List.of(existing));

        List<MachineAndEngineeringTool.MachineShiftLineItem> lines = List.of(
                MachineAndEngineeringTool.MachineShiftLineItem.builder()
                        .machineId(201L).shiftDays(new BigDecimal("0.5")).dailyRate(new BigDecimal("1200"))
                        .overtimeConfirmed(true).overtimeReason("夜间抢修").build(),
                MachineAndEngineeringTool.MachineShiftLineItem.builder()
                        .machineId(201L).shiftDays(new BigDecimal("0.5")).dailyRate(new BigDecimal("1200"))
                        .overtimeConfirmed(false).build()
        );

        McpToolResult result = tool.erpBatchRecordMachineShifts(1024L, "2026-11-27", lines, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getSummary()).contains("0.5").contains("1").contains("1.5");
        verify(machineShiftService, never()).batchCreateShifts(anyList());
    }

    @Test
    void batchRecordMachineShifts_overtimeConfirmed_createsDraftWithWarning() {
        ErpMachineShiftDO existing = new ErpMachineShiftDO();
        existing.setShiftDays(new BigDecimal("0.5"));
        when(machineShiftMapper.selectListByMachineAndDate(201L, LocalDate.of(2026, 11, 27)))
                .thenReturn(List.of(existing));

        when(machineShiftService.batchCreateShifts(anyList())).thenReturn(List.of(7002L));
        MachineShiftRespVO firstResp = new MachineShiftRespVO();
        firstResp.setId(7002L);
        firstResp.setNo("TB20261127002");
        firstResp.setStatus(0);
        when(machineShiftService.getShift(7002L)).thenReturn(firstResp);

        McpToolResult result = tool.erpBatchRecordMachineShifts(
                1024L,
                "2026-11-27",
                List.of(MachineAndEngineeringTool.MachineShiftLineItem.builder()
                        .machineId(201L)
                        .shiftDays(new BigDecimal("1.0"))
                        .dailyRate(new BigDecimal("1200"))
                        .overtimeConfirmed(true)
                        .overtimeReason("夜间抢修连续作业")
                        .build()),
                null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getWarnings()).hasSize(1);
        assertThat(result.getWarnings().get(0)).contains("1.5").contains("夜间抢修连续作业");
        assertThat(McpAuditContext.get().getWarnings()).hasSize(1);
        verify(machineShiftService).batchCreateShifts(anyList());
    }

    @Test
    void batchRecordMachineShifts_exceeds100Rows_returnsValidationError() {
        List<MachineAndEngineeringTool.MachineShiftLineItem> tooMany = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            tooMany.add(MachineAndEngineeringTool.MachineShiftLineItem.builder()
                    .machineId(201L).shiftDays(BigDecimal.ONE).dailyRate(BigDecimal.TEN).build());
        }

        McpToolResult result = tool.erpBatchRecordMachineShifts(1024L, "2026-11-27", tooMany, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getSummary()).contains("100");
        verifyNoInteractions(machineShiftService);
    }

    @Test
    void createDailyMeasureDraft_autoResolvesContractWarehouseAndPricingKeyword() {
        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());

        ErpContractDO draftOwner = ErpContractDO.builder().id(10L).projectId(1024L)
                .contractType(ContractTypeEnum.OWNER.getType()).status(ContractStatusEnum.DRAFT.getStatus()).build();
        ErpContractDO effectiveLease = ErpContractDO.builder().id(11L).projectId(1024L)
                .contractType(ContractTypeEnum.LEASE.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        ErpContractDO effectiveOwner = ErpContractDO.builder().id(12L).no("HT-OWNER-1").projectId(1024L)
                .contractType(ContractTypeEnum.OWNER.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        when(contractMapper.selectListByProjectId(1024L)).thenReturn(List.of(draftOwner, effectiveLease, effectiveOwner));

        ErpProjectWarehouseDO defWh = new ErpProjectWarehouseDO();
        defWh.setWarehouseId(200L);
        when(projectWarehouseMapper.selectDefaultByProjectId(1024L)).thenReturn(defWh);

        when(memoryService.getContent(anyString())).thenReturn(AiMemoryContentRespVO.builder()
                .section3Rows(Collections.emptyList()).build());
        PricingItemSimpleRespVO pipe = new PricingItemSimpleRespVO();
        pipe.setId(3113L);
        pipe.setCode("QD-001");
        pipe.setName("镀锌钢管 DN50");
        when(pricingItemService.getPricingItemSimpleList(1024L, 12L, null, null, "QD-001"))
                .thenReturn(List.of(pipe));

        when(dailyMeasureService.createDailyMeasure(any())).thenReturn(8001L);
        EngDailyMeasureRespVO detail = new EngDailyMeasureRespVO();
        detail.setId(8001L);
        detail.setNo("MRJL20261127001");
        detail.setStatus(0);
        detail.setTotalAmount(new BigDecimal("1500.00"));
        when(dailyMeasureService.getDailyMeasureDetail(8001L)).thenReturn(detail);

        List<MachineAndEngineeringTool.DailyMeasureLineItem> lines = List.of(
                MachineAndEngineeringTool.DailyMeasureLineItem.builder()
                        .pricingKeyword("QD-001").quantity(new BigDecimal("20")).build(),
                MachineAndEngineeringTool.DailyMeasureLineItem.builder()
                        .workCategory("DEMOLITION").sourceMode("CUSTOM")
                        .itemName("旧管拆除").unit("米").quantity(new BigDecimal("10"))
                        .unitPrice(new BigDecimal("30")).build()
        );

        McpToolResult result = tool.erpCreateDailyMeasureDraft(
                1024L, null, null, "2026-11-27", lines, "当日计量", "idem-dm-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.DAILY_MEASURE);
        assertThat(result.getBizRef().getBizId()).isEqualTo(8001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("MRJL20261127001");

        ArgumentCaptor<EngDailyMeasureSaveReqVO> captor = ArgumentCaptor.forClass(EngDailyMeasureSaveReqVO.class);
        verify(dailyMeasureService).createDailyMeasure(captor.capture());
        EngDailyMeasureSaveReqVO reqVO = captor.getValue();
        assertThat(reqVO.getContractId()).isEqualTo(12L);
        assertThat(reqVO.getWarehouseId()).isEqualTo(200L);
        assertThat(reqVO.getItems().get(0).getWorkCategory()).isEqualTo("NEW_INSTALL");
        assertThat(reqVO.getItems().get(0).getSourceMode()).isEqualTo("PRICING");
        assertThat(reqVO.getItems().get(0).getPricingItemId()).isEqualTo(3113L);
        assertThat(reqVO.getItems().get(1).getWorkCategory()).isEqualTo("DEMOLITION");
        assertThat(reqVO.getItems().get(1).getSourceMode()).isEqualTo("CUSTOM");

        verify(dailyMeasureService, never()).confirmDailyMeasure(anyLong());
    }

    @Test
    void createDailyMeasureDraft_multipleOwnerContracts_returnsAmbiguous() {
        ErpContractDO c1 = ErpContractDO.builder().id(12L).no("HT-1").name("一期主合同")
                .contractType(ContractTypeEnum.OWNER.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        ErpContractDO c2 = ErpContractDO.builder().id(13L).no("HT-2").name("二期主合同")
                .contractType(ContractTypeEnum.OWNER.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        when(contractMapper.selectListByProjectId(1024L)).thenReturn(List.of(c1, c2));

        McpToolResult result = tool.erpCreateDailyMeasureDraft(
                1024L, null, 200L, "2026-11-27",
                List.of(MachineAndEngineeringTool.DailyMeasureLineItem.builder()
                        .pricingItemId(3113L).quantity(BigDecimal.TEN).build()),
                null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getCandidates()).hasSize(2);
        verifyNoInteractions(dailyMeasureService);
    }

    @Test
    void createChangeOrderDraft_noEffectiveOwnerContract_returnsValidationErrorWithoutMedia() throws Exception {
        Path photo = allowedMediaDir.resolve("site.jpg");
        Files.write(photo, new byte[]{1, 2, 3});

        when(contractMapper.selectListByProjectId(1024L)).thenReturn(Collections.emptyList());

        McpToolResult result = tool.erpCreateChangeOrderDraft(
                1024L, null, "2026-11-27", null, null,
                "新增临时支架焊装", new BigDecimal("2"), new BigDecimal("16"),
                new BigDecimal("50"), null, "甲方指令", List.of(photo.toString()), null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verifyNoInteractions(changeOrderService, fileService);
    }

    @Test
    void createChangeOrderDraft_successWithMainContractPreferenceAndPhotos() throws Exception {
        Path photo = allowedMediaDir.resolve("visa.png");
        byte[] bytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        Files.write(photo, bytes);
        String imgUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/CHANGE_ORDER/visa.png";
        when(fileService.createFile(eq(bytes), eq("visa.png"), eq("ai-mcp/CHANGE_ORDER"), eq("image/png")))
                .thenReturn(imgUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(950L);
        fileDO.setUrl(imgUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        ErpContractDO mainContract = ErpContractDO.builder().id(12L).no("HT-MAIN").name("主合同")
                .contractType(ContractTypeEnum.OWNER.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        ErpContractDO suppContract = ErpContractDO.builder().id(13L).no("HT-SUPP").name("补充协议")
                .contractType(ContractTypeEnum.SUPPLEMENT.getType()).status(ContractStatusEnum.EFFECTIVE.getStatus()).build();
        when(contractMapper.selectListByProjectId(1024L)).thenReturn(List.of(mainContract, suppContract));

        when(changeOrderService.createChangeOrder(any())).thenReturn(9001L);
        EngChangeOrderRespVO detail = new EngChangeOrderRespVO();
        detail.setId(9001L);
        detail.setNo("BG20261127001");
        detail.setStatus(0);
        detail.setTotalAmount(new BigDecimal("800.00"));
        when(changeOrderService.getChangeOrderDetail(9001L)).thenReturn(detail);

        McpToolResult result = tool.erpCreateChangeOrderDraft(
                1024L, null, "2026-11-27", null, null,
                "三车间管道拆改", new BigDecimal("2"), new BigDecimal("16"),
                new BigDecimal("50"), new BigDecimal("800"), "甲方现场指令",
                List.of(photo.toString()), "现场已签认", "idem-co-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getBizRef().getBizType()).isEqualTo(DocumentBizTypeConstants.CHANGE_ORDER);
        assertThat(result.getBizRef().getBizId()).isEqualTo(9001L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("BG20261127001");
        assertThat(result.getWarnings()).hasSize(1);

        ArgumentCaptor<EngChangeOrderSaveReqVO> captor = ArgumentCaptor.forClass(EngChangeOrderSaveReqVO.class);
        verify(changeOrderService).createChangeOrder(captor.capture());
        EngChangeOrderSaveReqVO reqVO = captor.getValue();
        assertThat(reqVO.getContractId()).isEqualTo(12L);
        assertThat(reqVO.getChangeType()).isEqualTo("SITE_VISA");
        assertThat(reqVO.getImageUrls()).containsExactly(imgUrl);
        assertThat(reqVO.getAttachments()).hasSize(1);
        assertThat(reqVO.getAttachments().get(0).getFileId()).isEqualTo(950L);
        assertThat(reqVO.getAttachments().get(0).getFileUrl()).isEqualTo(imgUrl);

        verify(changeOrderService, never()).confirmChangeOrder(anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryMachineShifts_mapsFiltersAndDateRange() {
        MachineShiftRespVO shift = new MachineShiftRespVO();
        shift.setId(7001L);
        shift.setNo("TB20261127001");
        when(machineShiftService.getShiftPage(any()))
                .thenReturn(new PageResult<>(List.of(shift), 1L));

        McpToolResult result = tool.erpQueryMachineShifts(
                1024L, 201L, 88L, 12L, " 2026-11 ", 10, Boolean.FALSE,
                "2026-11-01", "2026-11-30", 2, 150);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(2);
        assertThat(data.get("pageSize")).isEqualTo(100);
        assertThat((List<MachineShiftRespVO>) data.get("items")).containsExactly(shift);

        ArgumentCaptor<MachineShiftPageReqVO> captor = ArgumentCaptor.forClass(MachineShiftPageReqVO.class);
        verify(machineShiftService).getShiftPage(captor.capture());
        MachineShiftPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getMachineId()).isEqualTo(201L);
        assertThat(req.getSupplierId()).isEqualTo(88L);
        assertThat(req.getContractId()).isEqualTo(12L);
        assertThat(req.getPeriodYm()).isEqualTo("2026-11");
        assertThat(req.getStatus()).isEqualTo(10);
        assertThat(req.getSettled()).isFalse();
        assertThat(req.getWorkDate()).containsExactly(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryDailyMeasures_mapsFiltersAndDateRange() {
        EngDailyMeasureRespVO dm = new EngDailyMeasureRespVO();
        dm.setId(8001L);
        dm.setNo("DJ20261127001");
        when(dailyMeasureService.getDailyMeasurePage(any()))
                .thenReturn(new PageResult<>(List.of(dm), 1L));

        McpToolResult result = tool.erpQueryDailyMeasures(
                1024L, 12L, 200L, " DJ2026 ", "2026-11", 0, Boolean.TRUE,
                null, "2026-11-30", null, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(20);
        assertThat((List<EngDailyMeasureRespVO>) data.get("items")).containsExactly(dm);

        ArgumentCaptor<EngDailyMeasurePageReqVO> captor = ArgumentCaptor.forClass(EngDailyMeasurePageReqVO.class);
        verify(dailyMeasureService).getDailyMeasurePage(captor.capture());
        EngDailyMeasurePageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getContractId()).isEqualTo(12L);
        assertThat(req.getWarehouseId()).isEqualTo(200L);
        assertThat(req.getNo()).isEqualTo("DJ2026");
        assertThat(req.getPeriodYm()).isEqualTo("2026-11");
        assertThat(req.getStatus()).isEqualTo(0);
        assertThat(req.getMeasured()).isTrue();
        assertThat(req.getMeasureDate()).containsExactly(LocalDate.of(2000, 1, 1), LocalDate.of(2026, 11, 30));
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryChangeOrders_mapsFiltersTitleAndDateRange() {
        EngChangeOrderRespVO co = new EngChangeOrderRespVO();
        co.setId(9001L);
        co.setNo("BG20261127001");
        co.setTitle("抽水签证");
        when(changeOrderService.getChangeOrderPage(any()))
                .thenReturn(new PageResult<>(List.of(co), 1L));

        McpToolResult result = tool.erpQueryChangeOrders(
                1024L, 12L, "BG2026", " 抽水 ", "SITE_VISA", "2026-11", 10, Boolean.FALSE,
                "2026-11-05", "2026-11-27", 1, 10);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(10);
        assertThat((List<EngChangeOrderRespVO>) data.get("items")).containsExactly(co);

        ArgumentCaptor<EngChangeOrderPageReqVO> captor = ArgumentCaptor.forClass(EngChangeOrderPageReqVO.class);
        verify(changeOrderService).getChangeOrderPage(captor.capture());
        EngChangeOrderPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getContractId()).isEqualTo(12L);
        assertThat(req.getNo()).isEqualTo("BG2026");
        assertThat(req.getTitle()).isEqualTo("抽水");
        assertThat(req.getChangeType()).isEqualTo("SITE_VISA");
        assertThat(req.getPeriodYm()).isEqualTo("2026-11");
        assertThat(req.getStatus()).isEqualTo(10);
        assertThat(req.getMeasured()).isFalse();
        assertThat(req.getOccurDate()).containsExactly(LocalDate.of(2026, 11, 5), LocalDate.of(2026, 11, 27));
    }

}
