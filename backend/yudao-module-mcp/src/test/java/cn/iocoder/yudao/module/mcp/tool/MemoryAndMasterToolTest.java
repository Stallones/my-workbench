package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemoryAndMasterToolTest {

    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private McpIdempotencyService idempotencyService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpWorkTypeService workTypeService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpMachineService machineService;

    private MemoryAndMasterTool masterTool;

    @BeforeEach
    void setUp() {
        masterTool = new MemoryAndMasterTool(
                memoryService, securityFrameworkService, idempotencyService, projectService,
                workerService, teamService, workTypeService, supplierService,
                purchaseCatalogService, pricingItemService, warehouseService,
                projectWarehouseMapper, machineService);
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void updateWorker_returnsOnlySafeSummary() {
        long id = 1001L;
        WorkerRespVO worker = new WorkerRespVO();
        worker.setId(id);
        worker.setNo("GR001");
        worker.setName("张三");
        worker.setStatus(0);
        worker.setIdCard("321102199001011234");
        worker.setMobile("13800138000");
        worker.setDefaultDailyWage(new BigDecimal("411.11"));
        worker.setEffectiveDailyWage(new BigDecimal("422.22"));
        worker.setWorkTypeDefaultDailyWage(new BigDecimal("333.33"));
        worker.setBankName("工商银行苏州分行");
        worker.setBankAccount("6222020200112233445");
        worker.setBankAccountName("张三");
        worker.setTaxType("SALARY");
        when(workerService.getWorkerVO(id)).thenReturn(worker);

        McpToolResult result = masterTool.erpUpsertMasterData(
                "WORKER", "张三", null, "{\"id\":1001}", null);

        verify(workerService).updateWorker(any());
        assertThat(safeData(result))
                .containsOnlyKeys("id", "no", "name", "status")
                .containsEntry("id", id)
                .containsEntry("no", "GR001")
                .containsEntry("name", "张三")
                .containsEntry("status", 0);
        assertThat(McpIsoJsonSupport.toJson(result))
                .doesNotContain("idCard", "mobile", "bankName", "bankAccount", "bankAccountName",
                        "taxType", "defaultDailyWage", "effectiveDailyWage", "workTypeDefaultDailyWage")
                .doesNotContain("321102199001011234", "13800138000", "工商银行苏州分行",
                        "6222020200112233445", "411.11", "422.22", "333.33");
    }

    @Test
    void updateTeam_returnsOnlySafeSummary() {
        long id = 1501L;
        TeamRespVO team = new TeamRespVO();
        team.setId(id);
        team.setNo("T0001");
        team.setName("木工一班");
        team.setProjectName("内部项目名称");
        team.setLeaderWorkerName("李四");
        team.setRemark("内部备注");
        team.setStatus(0);
        when(teamService.getTeamVO(id)).thenReturn(team);

        McpToolResult result = masterTool.erpUpsertMasterData(
                "TEAM", "木工一班", null, "{\"id\":1501}", null);

        verify(teamService).updateTeam(any());
        assertThat(safeData(result))
                .containsOnlyKeys("id", "no", "name", "status")
                .containsEntry("id", id)
                .containsEntry("no", "T0001")
                .containsEntry("name", "木工一班")
                .containsEntry("status", 0);
        assertThat(McpIsoJsonSupport.toJson(result))
                .doesNotContain("projectName", "leaderWorkerName", "remark", "内部项目名称", "内部备注");
    }

    @Test
    void updateSupplier_returnsOnlySafeSummary() {
        long id = 2001L;
        ErpSupplierDO existing = new ErpSupplierDO()
                .setId(id)
                .setName("顺达五金")
                .setStatus(0)
                .setSort(10);
        ErpSupplierDO sensitive = new ErpSupplierDO()
                .setId(id)
                .setName("顺达五金")
                .setSupplierType("MATERIAL")
                .setContact("王五")
                .setMobile("13900139000")
                .setTelephone("0512-66668888")
                .setEmail("vendor@example.com")
                .setTaxNo("91320500ABCDEF123X")
                .setTaxPercent(new BigDecimal("13.57"))
                .setBankName("建设银行苏州分行")
                .setBankAccount("6217000012345678901")
                .setBankAddress("苏州工业园区支行")
                .setStatus(0)
                .setSort(10);
        when(supplierService.getSupplier(id)).thenReturn(existing, sensitive);

        McpToolResult result = masterTool.erpUpsertMasterData(
                "SUPPLIER", "顺达五金", null, "{\"id\":2001}", null);

        verify(supplierService).updateSupplier(any());
        assertThat(safeData(result))
                .containsOnlyKeys("id", "name", "status")
                .containsEntry("id", id)
                .containsEntry("name", "顺达五金")
                .containsEntry("status", 0);
        assertThat(McpIsoJsonSupport.toJson(result))
                .doesNotContain("taxNo", "taxPercent", "bankName", "bankAccount", "bankAddress",
                        "contact", "mobile", "telephone", "email")
                .doesNotContain("91320500ABCDEF123X", "13.57", "建设银行苏州分行",
                        "6217000012345678901", "苏州工业园区支行", "13900139000", "vendor@example.com");
    }

    @Test
    void updateCatalog_returnsOnlySafeSummary() {
        long id = 3001L;
        ErpPurchaseCatalogDO existing = new ErpPurchaseCatalogDO()
                .setId(id)
                .setName("开平板")
                .setSpec("6mm")
                .setUnit("t")
                .setCategory("PIPE_FITTING")
                .setSupplierId(9001L)
                .setStatus(0);
        ErpPurchaseCatalogDO sensitive = new ErpPurchaseCatalogDO()
                .setId(id)
                .setCode("CGQD0001")
                .setName("开平板")
                .setRefUnitPrice(new BigDecimal("8765.43"))
                .setDefaultInvoiceType("SPECIAL")
                .setDefaultTaxPercent(new BigDecimal("13.57"))
                .setCumulativeAmount(new BigDecimal("123456.78"))
                .setStatus(0);
        when(purchaseCatalogService.getPurchaseCatalog(id)).thenReturn(existing, sensitive);

        McpToolResult result = masterTool.erpUpsertMasterData(
                "CATALOG", "开平板", null, "{\"id\":3001}", null);

        verify(purchaseCatalogService).updatePurchaseCatalog(any());
        assertThat(safeData(result))
                .containsOnlyKeys("id", "code", "name", "status")
                .containsEntry("id", id)
                .containsEntry("code", "CGQD0001")
                .containsEntry("name", "开平板")
                .containsEntry("status", 0);
        assertThat(McpIsoJsonSupport.toJson(result))
                .doesNotContain("refUnitPrice", "defaultInvoiceType", "defaultTaxPercent",
                        "cumulativeAmount", "supplierId")
                .doesNotContain("8765.43", "13.57", "123456.78", "SPECIAL");
    }

    @Test
    void updateMachine_returnsOnlySafeSummary() {
        long id = 4001L;
        MachineRespVO existing = new MachineRespVO();
        existing.setId(id);
        existing.setOwnershipType("LEASED");
        existing.setSupplierId(99L);
        existing.setBillingUnit("DAY");
        existing.setDefaultDailyRate(new BigDecimal("1234.56"));
        existing.setFuelIncluded(true);
        existing.setRepairIncluded(true);
        MachineRespVO sensitive = new MachineRespVO();
        sensitive.setId(id);
        sensitive.setNo("JX20260001");
        sensitive.setName("25T汽车吊");
        sensitive.setOwnershipType("LEASED");
        sensitive.setSupplierId(99L);
        sensitive.setSupplierName("某某机械租赁");
        sensitive.setBillingUnit("DAY");
        sensitive.setDefaultDailyRate(new BigDecimal("2345.67"));
        sensitive.setFuelIncluded(true);
        sensitive.setRepairIncluded(true);
        sensitive.setStatus(0);
        when(machineService.getMachine(id)).thenReturn(existing, sensitive);

        McpToolResult result = masterTool.erpUpsertMasterData(
                "MACHINE", "25T汽车吊", null, "{\"id\":4001}", null);

        verify(machineService).updateMachine(any());
        assertThat(safeData(result))
                .containsOnlyKeys("id", "no", "name", "status", "ownershipType")
                .containsEntry("id", id)
                .containsEntry("no", "JX20260001")
                .containsEntry("name", "25T汽车吊")
                .containsEntry("status", 0)
                .containsEntry("ownershipType", "LEASED");
        assertThat(McpIsoJsonSupport.toJson(result))
                .doesNotContain("defaultDailyRate", "fuelIncluded", "repairIncluded",
                        "supplierId", "supplierName", "billingUnit")
                .doesNotContain("1234.56", "2345.67", "某某机械租赁");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> safeData(McpToolResult result) {
        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getData()).isInstanceOf(Map.class);
        return (Map<String, Object>) result.getData();
    }
}
