package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpConfirmTokenService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Group F：通用批量引擎工具单元测试（红线硬拦截 / 权限动态校验 / 逐行 Dry-Run / 两阶段单次令牌 / 单事务 / 幂等）
 */
@ExtendWith(MockitoExtension.class)
class BatchEngineToolTest {

    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpOwnerSuppliedInService ownerSuppliedInService;
    @Mock
    private ErpEngDailyMeasureService dailyMeasureService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private final Map<String, String> redisStore = new ConcurrentHashMap<>();
    private McpConfirmTokenService confirmTokenService;
    private McpIdempotencyService idempotencyService;
    private BatchEngineTool batchEngineTool;

    @BeforeEach
    void setUp() {
        redisStore.clear();
        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().doAnswer(inv -> {
            redisStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), any(Duration.class));
        lenient().when(valueOperations.get(anyString())).thenAnswer(inv -> redisStore.get(inv.<String>getArgument(0)));
        lenient().when(valueOperations.getAndDelete(anyString())).thenAnswer(inv -> redisStore.remove(inv.<String>getArgument(0)));

        confirmTokenService = new McpConfirmTokenService(stringRedisTemplate);
        idempotencyService = new McpIdempotencyService(stringRedisTemplate);

        batchEngineTool = new BatchEngineTool(
                securityFrameworkService,
                confirmTokenService,
                idempotencyService,
                workerService,
                supplierService,
                purchaseCatalogService,
                machineService,
                machineShiftService,
                machineShiftMapper,
                reimburseService,
                ownerSuppliedInService,
                dailyMeasureService,
                projectWarehouseMapper,
                contractMapper);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void financialBlacklist_throwsAccessDeniedExceptionInPreviewAndCommit() {
        lenient().when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);

        List<String> forbiddenOps = List.of(
                "PAYMENT_CREATE",
                "FIN_PAYMENT_CREATE",
                "OWNER_RECEIPT_CREATE",
                "RETENTION_RELEASE",
                "FUND_TRANSFER",
                "ACCOUNT_TRANSFER",
                "OTHER_ENTRY_CREATE",
                "FIN_INVOICE_CREATE",
                "PAYROLL_CONFIRM",
                "REIMBURSE_APPROVE",
                "REIMBURSE_SETTLE",
                "REIMBURSE_UNSETTLE",
                "MACHINE_SHIFT_VOID",
                "SALARY_PAY"
        );

        for (String op : forbiddenOps) {
            assertThatThrownBy(() -> batchEngineTool.erpBatchPreview(
                    op, 1024L, "[{\"name\":\"test\"}]", null))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("财务写入、审批与资金过账操作禁止通过 AI 批量引擎执行");
        }

        // 即使 Redis 中存在恶意伪造的财务动作令牌，commit 阶段也必须二次硬拦截并抛出 AccessDeniedException
        String forgedToken = confirmTokenService.issue(
                "BATCH_COMMIT:FIN_PAYMENT_CREATE",
                "dummy-fp",
                Map.of("operation", "FIN_PAYMENT_CREATE", "rows", List.of(Map.of("amount", "100"))));

        assertThatThrownBy(() -> batchEngineTool.erpBatchCommit(forgedToken, null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("财务写入、审批与资金过账操作禁止通过 AI 批量引擎执行");

        verifyNoInteractions(workerService, supplierService, purchaseCatalogService, machineService,
                machineShiftService, reimburseService, ownerSuppliedInService, dailyMeasureService);
    }

    @Test
    void missingWritePermission_throwsAccessDeniedInPreviewAndCommit() {
        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(false);

        assertThatThrownBy(() -> batchEngineTool.erpBatchPreview(
                "WORKER_CREATE", null,
                "[{\"name\":\"张三\",\"idCard\":\"110101199001011234\"}]", null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("erp:worker:create");

        // 模拟预览时有权限、提交前权限被收回 -> commit 二次鉴权拦截
        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(true);
        McpToolResult previewResult = batchEngineTool.erpBatchPreview(
                "WORKER_CREATE", null,
                "[{\"name\":\"张三\",\"idCard\":\"110101199001011234\"}]", null);
        assertThat(previewResult.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);

        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(false);
        assertThatThrownBy(() -> batchEngineTool.erpBatchCommit(previewResult.getConfirmToken(), null))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("erp:worker:create");

        verifyNoInteractions(workerService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void rowValidationErrors_returnRowErrorsWithoutIssuingToken() {
        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(true);

        // 第 1 行合法，第 2 行缺 idCard，第 3 行缺 name 且日工价为负
        String rowsJson = """
                [
                  {"name": "张三", "idCard": "110101199001011234", "defaultDailyWage": 350},
                  {"name": "李四"},
                  {"idCard": "110101199001019999", "defaultDailyWage": -10}
                ]
                """;
        McpToolResult result = batchEngineTool.erpBatchPreview("WORKER_CREATE", null, rowsJson, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getConfirmToken()).isNull();
        assertThat(redisStore).isEmpty();

        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data).containsEntry("operation", "WORKER_CREATE");
        assertThat(data).containsEntry("totalCount", 3);
        assertThat(data).containsEntry("validCount", 1);
        assertThat(data).containsEntry("errorCount", 3);

        List<BatchEngineTool.RowError> rowErrors = (List<BatchEngineTool.RowError>) data.get("rowErrors");
        assertThat(rowErrors).hasSize(3);
        assertThat(rowErrors).anySatisfy(err -> {
            assertThat(err.getRowIndex()).isEqualTo(2);
            assertThat(err.getField()).isEqualTo("idCard");
        });
        assertThat(rowErrors).anySatisfy(err -> {
            assertThat(err.getRowIndex()).isEqualTo(3);
            assertThat(err.getField()).isEqualTo("name");
        });
        assertThat(rowErrors).anySatisfy(err -> {
            assertThat(err.getRowIndex()).isEqualTo(3);
            assertThat(err.getField()).isEqualTo("defaultDailyWage");
        });

        // 超过 100 行上限也必须拦截且不签发 token
        List<String> overLimitRows = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            overLimitRows.add("{\"name\":\"工人" + i + "\",\"idCard\":\"11010119900101" + String.format("%04d", i) + "\"}");
        }
        McpToolResult overLimitResult = batchEngineTool.erpBatchPreview(
                "WORKER_CREATE", null, "[" + String.join(",", overLimitRows) + "]", null);
        assertThat(overLimitResult.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(overLimitResult.getConfirmToken()).isNull();
        assertThat(redisStore).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void machineShiftOvertimeWithoutConfirm_returnsRowErrorsWithoutToken() {
        when(securityFrameworkService.hasPermission("erp:machine-shift:create")).thenReturn(true);
        MachineRespVO machineVO = new MachineRespVO();
        machineVO.setId(201L);
        machineVO.setDefaultDailyRate(new BigDecimal("1200.00"));
        when(machineService.getMachine(201L)).thenReturn(machineVO);

        // 已有台班 0.5 天 + 本批同机同日 0.5 + 0.5 = 1.5 天 > 1 天，未传 overtimeConfirmed -> 拦截
        ErpMachineShiftDO existing = new ErpMachineShiftDO();
        existing.setShiftDays(new BigDecimal("0.5"));
        when(machineShiftMapper.selectListByMachineAndDate(201L, LocalDate.parse("2026-11-27")))
                .thenReturn(List.of(existing));

        String rowsJson = """
                [
                  {"machineId": 201, "workDate": "2026-11-27", "shiftDays": 0.5},
                  {"machineId": 201, "workDate": "2026-11-27", "shiftDays": 0.5, "overtimeConfirmed": true}
                ]
                """;
        McpToolResult result = batchEngineTool.erpBatchPreview("MACHINE_SHIFT_CREATE", 1024L, rowsJson, null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getConfirmToken()).isNull();
        assertThat(redisStore).isEmpty();

        Map<String, Object> data = (Map<String, Object>) result.getData();
        List<BatchEngineTool.RowError> rowErrors = (List<BatchEngineTool.RowError>) data.get("rowErrors");
        assertThat(rowErrors).hasSize(2);
        assertThat(rowErrors.get(0).getRowIndex()).isEqualTo(1);
        assertThat(rowErrors.get(0).getField()).isEqualTo("overtimeConfirmed");
        assertThat(rowErrors.get(1).getRowIndex()).isEqualTo(2);
        assertThat(rowErrors.get(1).getField()).isEqualTo("overtimeReason");
    }

    @Test
    @SuppressWarnings("unchecked")
    void workerCreate_fullPreviewToCommitFlow_andSingleUseAndIdempotency() {
        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(true);
        when(workerService.createWorker(any(WorkerSaveReqVO.class))).thenReturn(101L, 102L);

        String rowsJson = """
                [
                  {"name": "张伟", "idCard": "110101199001011001", "mobile": "13800000001", "defaultDailyWage": 380.50},
                  {"name": "王磊", "idCard": "110101199202022002", "entryDate": "2026-11-20", "remark": "焊工"}
                ]
                """;
        McpToolResult preview = batchEngineTool.erpBatchPreview("WORKER_CREATE", null, rowsJson, "新进场焊工");
        assertThat(preview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        String token = preview.getConfirmToken();
        assertThat(token).startsWith("tk_");
        Map<String, Object> previewData = (Map<String, Object>) preview.getData();
        assertThat(previewData).containsEntry("batchToken", token);
        assertThat(previewData).containsEntry("rowCount", 2);

        // 首次提交成功（带幂等键）
        McpToolResult commit = batchEngineTool.erpBatchCommit(token, "idem-worker-batch-1");
        assertThat(commit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> commitData = (Map<String, Object>) commit.getData();
        assertThat(commitData).containsEntry("operation", "WORKER_CREATE");
        assertThat(commitData).containsEntry("committedCount", 2);
        assertThat((List<Long>) commitData.get("createdIds")).containsExactly(101L, 102L);

        ArgumentCaptor<WorkerSaveReqVO> captor = ArgumentCaptor.forClass(WorkerSaveReqVO.class);
        verify(workerService, times(2)).createWorker(captor.capture());
        assertThat(captor.getAllValues().get(0).getName()).isEqualTo("张伟");
        assertThat(captor.getAllValues().get(0).getDefaultDailyWage()).isEqualByComparingTo("380.50");
        assertThat(captor.getAllValues().get(1).getEntryDate()).isEqualTo(LocalDate.parse("2026-11-20"));

        // 1. 同一 token 无幂等键重放 -> 必须拒绝（单次消费防重）
        McpToolResult replayResult = batchEngineTool.erpBatchCommit(token, null);
        assertThat(replayResult.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(workerService, times(2)).createWorker(any());

        // 2. 相同幂等键重试 -> 命中幂等缓存，直接返回历史 OK 结果且不再写库
        McpAuditContext.clear();
        McpToolResult idemResult = batchEngineTool.erpBatchCommit(token, "idem-worker-batch-1");
        assertThat(idemResult.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(McpAuditContext.get().isIdempotentHit()).isTrue();
        verify(workerService, times(2)).createWorker(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void machineShiftCreate_fullPreviewToCommitFlow() {
        when(securityFrameworkService.hasPermission("erp:machine-shift:create")).thenReturn(true);
        MachineRespVO machineVO = new MachineRespVO();
        machineVO.setId(205L);
        machineVO.setDefaultDailyRate(new BigDecimal("1500.00"));
        when(machineService.getMachine(205L)).thenReturn(machineVO);
        when(machineShiftMapper.selectListByMachineAndDate(205L, LocalDate.parse("2026-11-27")))
                .thenReturn(Collections.emptyList());
        when(machineShiftService.batchCreateShifts(anyList())).thenReturn(List.of(501L, 502L));

        String rowsJson = """
                [
                  {
                    "machineId": 205,
                    "workDate": "2026-11-27",
                    "shiftDays": 1.0,
                    "overtimeConfirmed": true,
                    "overtimeReason": "夜间抢工吊装",
                    "operatorName": "赵师傅"
                  },
                  {
                    "machineId": 205,
                    "workDate": "2026-11-27",
                    "shiftDays": 0.5,
                    "dailyRate": 1600,
                    "overtimeConfirmed": true,
                    "overtimeReason": "夜间抢工吊装"
                  }
                ]
                """;
        McpToolResult preview = batchEngineTool.erpBatchPreview("MACHINE_SHIFT_CREATE", 1024L, rowsJson, "吊车台班");
        assertThat(preview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);

        McpToolResult commit = batchEngineTool.erpBatchCommit(preview.getConfirmToken(), null);
        assertThat(commit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(McpAuditContext.get().getProjectId()).isEqualTo(1024L);

        Map<String, Object> commitData = (Map<String, Object>) commit.getData();
        assertThat(commitData).containsEntry("committedCount", 2);
        assertThat((List<Long>) commitData.get("createdIds")).containsExactly(501L, 502L);

        ArgumentCaptor<List<MachineShiftSaveReqVO>> captor = ArgumentCaptor.forClass(List.class);
        verify(machineShiftService, times(1)).batchCreateShifts(captor.capture());
        List<MachineShiftSaveReqVO> saved = captor.getValue();
        assertThat(saved).hasSize(2);
        assertThat(saved.get(0).getProjectId()).isEqualTo(1024L);
        assertThat(saved.get(0).getDailyRate()).isEqualByComparingTo("1500.00");
        assertThat(saved.get(1).getDailyRate()).isEqualByComparingTo("1600");
        assertThat(saved.get(0).getOvertimeConfirmed()).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void reimburseDraftCreate_fullPreviewToCommitFlow() {
        when(securityFrameworkService.hasPermission("erp:reimburse:create")).thenReturn(true);
        when(reimburseService.createReimburse(any(ReimburseSaveReqVO.class))).thenReturn(701L, 702L);

        String rowsJson = """
                [
                  {
                    "claimantName": "刘工",
                    "amount": 185.50,
                    "summary": "工程车加柴油",
                    "expenseCategory": "FUEL",
                    "originalPayChannel": "WECHAT",
                    "expenseDate": "2026-11-26"
                  },
                  {
                    "claimantName": "陈班长",
                    "amount": 96,
                    "summary": "现场五金配件垫付"
                  }
                ]
                """;
        McpToolResult preview = batchEngineTool.erpBatchPreview("REIMBURSE_DRAFT_CREATE", 2048L, rowsJson, null);
        assertThat(preview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);

        McpToolResult commit = batchEngineTool.erpBatchCommit(preview.getConfirmToken(), "idem-reimb-1");
        assertThat(commit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> commitData = (Map<String, Object>) commit.getData();
        assertThat(commitData).containsEntry("committedCount", 2);
        assertThat((List<Long>) commitData.get("createdIds")).containsExactly(701L, 702L);

        ArgumentCaptor<ReimburseSaveReqVO> captor = ArgumentCaptor.forClass(ReimburseSaveReqVO.class);
        verify(reimburseService, times(2)).createReimburse(captor.capture());
        verify(reimburseService, never()).approveReimburse(any());
        verify(reimburseService, never()).batchApproveReimburse(any());
        verify(reimburseService, never()).batchSettleReimburse(any());

        assertThat(captor.getAllValues().get(0).getProjectId()).isEqualTo(2048L);
        assertThat(captor.getAllValues().get(0).getExpenseCategory()).isEqualTo("FUEL");
        assertThat(captor.getAllValues().get(0).getAmount()).isEqualByComparingTo("185.50");
        assertThat(captor.getAllValues().get(1).getExpenseCategory()).isEqualTo("OTHER");
    }

    @Test
    @SuppressWarnings("unchecked")
    void ownerSuppliedInAndDailyMeasureDraft_autoResolveDefaultsAndCreateDraftOnly() {
        when(securityFrameworkService.hasPermission("erp:owner-supplied:create")).thenReturn(true);
        when(securityFrameworkService.hasPermission("erp:daily-measure:create")).thenReturn(true);

        ErpProjectWarehouseDO defWh = new ErpProjectWarehouseDO();
        defWh.setProjectId(1024L);
        defWh.setWarehouseId(88L);
        when(projectWarehouseMapper.selectDefaultByProjectId(1024L)).thenReturn(defWh);

        ErpContractDO ownerContract = new ErpContractDO();
        ownerContract.setId(99L);
        ownerContract.setProjectId(1024L);
        ownerContract.setContractType(ContractTypeEnum.OWNER.getType());
        ownerContract.setStatus(ContractStatusEnum.EFFECTIVE.getStatus());
        when(contractMapper.selectListByProjectId(1024L)).thenReturn(List.of(ownerContract));

        when(ownerSuppliedInService.createOwnerSuppliedIn(any(ErpOwnerSuppliedInSaveReqVO.class))).thenReturn(801L);
        when(dailyMeasureService.createDailyMeasure(any(EngDailyMeasureSaveReqVO.class))).thenReturn(901L);

        // 1. OWNER_SUPPLIED_IN_CREATE
        String ownerRows = """
                [
                  {
                    "inTime": "2026-11-27T09:00:00",
                    "items": [{"pricingItemId": 3001, "count": 12.5}]
                  }
                ]
                """;
        McpToolResult ownerPreview = batchEngineTool.erpBatchPreview("OWNER_SUPPLIED_IN_CREATE", 1024L, ownerRows, null);
        assertThat(ownerPreview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        McpToolResult ownerCommit = batchEngineTool.erpBatchCommit(ownerPreview.getConfirmToken(), null);
        assertThat(ownerCommit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<ErpOwnerSuppliedInSaveReqVO> ownerCaptor = ArgumentCaptor.forClass(ErpOwnerSuppliedInSaveReqVO.class);
        verify(ownerSuppliedInService).createOwnerSuppliedIn(ownerCaptor.capture());
        assertThat(ownerCaptor.getValue().getProjectId()).isEqualTo(1024L);
        assertThat(ownerCaptor.getValue().getWarehouseId()).isEqualTo(88L);
        assertThat(ownerCaptor.getValue().getItems()).hasSize(1);

        // 2. DAILY_MEASURE_DRAFT_CREATE
        String measureRows = """
                [
                  {
                    "measureDate": "2026-11-27",
                    "items": [{"workCategory": "NEW_INSTALL", "pricingItemId": 3001, "quantity": 5}]
                  }
                ]
                """;
        McpToolResult measurePreview = batchEngineTool.erpBatchPreview("DAILY_MEASURE_DRAFT_CREATE", 1024L, measureRows, null);
        assertThat(measurePreview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        McpToolResult measureCommit = batchEngineTool.erpBatchCommit(measurePreview.getConfirmToken(), null);
        assertThat(measureCommit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<EngDailyMeasureSaveReqVO> measureCaptor = ArgumentCaptor.forClass(EngDailyMeasureSaveReqVO.class);
        verify(dailyMeasureService).createDailyMeasure(measureCaptor.capture());
        verify(dailyMeasureService, never()).createAndConfirmDailyMeasure(any());
        verify(dailyMeasureService, never()).confirmDailyMeasure(anyLong());
        assertThat(measureCaptor.getValue().getProjectId()).isEqualTo(1024L);
        assertThat(measureCaptor.getValue().getWarehouseId()).isEqualTo(88L);
        assertThat(measureCaptor.getValue().getContractId()).isEqualTo(99L);
    }

    @Test
    void commitExceptionPropagatesForTransactionRollback() {
        when(securityFrameworkService.hasPermission("erp:supplier:create")).thenReturn(true);
        when(supplierService.quickCreateSupplier(any()))
                .thenReturn(1L)
                .thenThrow(new RuntimeException("模拟第二行数据库约束异常"));

        String rowsJson = """
                [
                  {"name": "供应商A"},
                  {"name": "供应商B"}
                ]
                """;
        McpToolResult preview = batchEngineTool.erpBatchPreview("SUPPLIER_CREATE", null, rowsJson, null);
        assertThat(preview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);

        assertThatThrownBy(() -> batchEngineTool.erpBatchCommit(preview.getConfirmToken(), "idem-fail-1"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("模拟第二行数据库约束异常");
    }

    @Test
    @SuppressWarnings("unchecked")
    void workerCreate_defaultsToDisabledStatusAndSetsWorkerBizRef() {
        when(securityFrameworkService.hasPermission("erp:worker:create")).thenReturn(true);
        when(workerService.createWorker(any(WorkerSaveReqVO.class))).thenReturn(31L);

        String rowsJson = """
                [
                  {"name": "测试停用工", "idCard": "321102199001018888", "defaultDailyWage": 320}
                ]
                """;
        McpToolResult preview = batchEngineTool.erpBatchPreview("WORKER_CREATE", 2L, rowsJson, null);
        assertThat(preview.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);

        McpToolResult commit = batchEngineTool.erpBatchCommit(preview.getConfirmToken(), null);
        assertThat(commit.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(commit.getSummary()).contains("默认置为停用状态");
        assertThat(commit.getBizRef()).isNotNull();
        assertThat(commit.getBizRef().getBizType()).isEqualTo("WORKER");
        assertThat(commit.getBizRef().getBizId()).isEqualTo(31L);

        ArgumentCaptor<WorkerSaveReqVO> workerCaptor = ArgumentCaptor.forClass(WorkerSaveReqVO.class);
        verify(workerService).createWorker(workerCaptor.capture());
        assertThat(workerCaptor.getValue().getStatus())
                .isEqualTo(cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum.DISABLED.getStatus());
    }

}
