package cn.iocoder.yudao.module.mcp.service.log;

import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogRespVO;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

import java.sql.ResultSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class McpLogBizStatusResolverTest {

    @Test
    void enrich_mapsLiveStatusesAndMarksDeletedRecords() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        doAnswer(inv -> {
            String sql = inv.getArgument(0);
            RowCallbackHandler handler = inv.getArgument(1);
            if (sql.contains("erp_purchase_in")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(19L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(20);
                handler.processRow(rs);
            } else if (sql.contains("erp_worker")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(31L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(20);
                handler.processRow(rs);
            } else if (sql.contains("erp_supplier")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(5L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(1);
                handler.processRow(rs);
            } else if (sql.contains("erp_purchase_catalog")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(6L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(0);
                handler.processRow(rs);
            } else if (sql.contains("erp_machine")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(7L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(1);
                handler.processRow(rs);
            } else if (sql.contains("erp_team")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(8L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(20);
                handler.processRow(rs);
            } else if (sql.contains("erp_stock_in")) {
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(9L);
                org.mockito.Mockito.when(rs.getObject("status")).thenReturn(10);
                handler.processRow(rs);
            }
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class), any(Object[].class));

        McpLogRespVO purchaseLog = new McpLogRespVO();
        purchaseLog.setBizType("PURCHASE_IN");
        purchaseLog.setBizId(19L);

        McpLogRespVO workerLog = new McpLogRespVO();
        workerLog.setBizType("WORKER");
        workerLog.setBizId(31L);

        McpLogRespVO supplierLog = new McpLogRespVO();
        supplierLog.setBizType("SUPPLIER");
        supplierLog.setBizId(5L);

        McpLogRespVO catalogLog = new McpLogRespVO();
        catalogLog.setBizType("CATALOG");
        catalogLog.setBizId(6L);

        McpLogRespVO machineLog = new McpLogRespVO();
        machineLog.setBizType("MACHINE");
        machineLog.setBizId(7L);

        McpLogRespVO teamLog = new McpLogRespVO();
        teamLog.setBizType("TEAM");
        teamLog.setBizId(8L);

        McpLogRespVO ownerInLog = new McpLogRespVO();
        ownerInLog.setBizType("OWNER_SUPPLIED_IN");
        ownerInLog.setBizId(9L);

        McpLogRespVO deletedLog = new McpLogRespVO();
        deletedLog.setBizType("PURCHASE_IN");
        deletedLog.setBizId(999L);

        McpLogBizStatusResolver resolver = new McpLogBizStatusResolver(jdbcTemplate);
        resolver.enrich(List.of(purchaseLog, workerLog, supplierLog, catalogLog, machineLog, teamLog, ownerInLog, deletedLog));

        assertThat(purchaseLog.getCurrentBizStatus()).isEqualTo(20);
        assertThat(purchaseLog.getCurrentBizStatusLabel()).isEqualTo("已审核入库");
        assertThat(purchaseLog.getCurrentBizStatusColor()).isEqualTo("success");

        assertThat(workerLog.getCurrentBizStatus()).isEqualTo(20);
        assertThat(workerLog.getCurrentBizStatusLabel()).isEqualTo("停用");
        assertThat(workerLog.getCurrentBizStatusColor()).isEqualTo("warning");

        assertThat(supplierLog.getCurrentBizStatus()).isEqualTo(1);
        assertThat(supplierLog.getCurrentBizStatusLabel()).isEqualTo("停用");
        assertThat(supplierLog.getCurrentBizStatusColor()).isEqualTo("warning");

        assertThat(catalogLog.getCurrentBizStatus()).isEqualTo(0);
        assertThat(catalogLog.getCurrentBizStatusLabel()).isEqualTo("启用");
        assertThat(catalogLog.getCurrentBizStatusColor()).isEqualTo("success");

        assertThat(machineLog.getCurrentBizStatus()).isEqualTo(1);
        assertThat(machineLog.getCurrentBizStatusLabel()).isEqualTo("停用");
        assertThat(machineLog.getCurrentBizStatusColor()).isEqualTo("warning");

        assertThat(teamLog.getCurrentBizStatus()).isEqualTo(20);
        assertThat(teamLog.getCurrentBizStatusLabel()).isEqualTo("停用");
        assertThat(teamLog.getCurrentBizStatusColor()).isEqualTo("warning");

        assertThat(ownerInLog.getCurrentBizStatus()).isEqualTo(10);
        assertThat(ownerInLog.getCurrentBizStatusLabel()).isEqualTo("待审核");
        assertThat(ownerInLog.getCurrentBizStatusColor()).isEqualTo("processing");

        assertThat(deletedLog.getCurrentBizStatus()).isNull();
        assertThat(deletedLog.getCurrentBizStatusLabel()).isEqualTo("已删除");
        assertThat(deletedLog.getCurrentBizStatusColor()).isEqualTo("default");
    }

    @Test
    void enrich_handlesConstructionLogWithoutStatusColumnAndMealRecord() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        doAnswer(inv -> {
            String sql = inv.getArgument(0);
            RowCallbackHandler handler = inv.getArgument(1);
            if (sql.contains("erp_construction_log")) {
                assertThat(sql).startsWith("SELECT id FROM erp_construction_log");
                ResultSet rs = mock(ResultSet.class);
                org.mockito.Mockito.when(rs.getLong("id")).thenReturn(101L);
                handler.processRow(rs);
            } else if (sql.contains("erp_meal_record")) {
                assertThat(sql).startsWith("SELECT id, status FROM erp_meal_record");
                ResultSet rsDraft = mock(ResultSet.class);
                org.mockito.Mockito.when(rsDraft.getLong("id")).thenReturn(201L);
                org.mockito.Mockito.when(rsDraft.getObject("status")).thenReturn(0);
                handler.processRow(rsDraft);

                ResultSet rsConfirmed = mock(ResultSet.class);
                org.mockito.Mockito.when(rsConfirmed.getLong("id")).thenReturn(202L);
                org.mockito.Mockito.when(rsConfirmed.getObject("status")).thenReturn(10);
                handler.processRow(rsConfirmed);
            }
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class), any(Object[].class));

        McpLogRespVO presentConstructionLog = new McpLogRespVO();
        presentConstructionLog.setBizType("CONSTRUCTION_LOG");
        presentConstructionLog.setBizId(101L);

        McpLogRespVO deletedConstructionLog = new McpLogRespVO();
        deletedConstructionLog.setBizType("CONSTRUCTION_LOG");
        deletedConstructionLog.setBizId(102L);

        McpLogRespVO draftMealLog = new McpLogRespVO();
        draftMealLog.setBizType("MEAL_RECORD");
        draftMealLog.setBizId(201L);

        McpLogRespVO confirmedMealLog = new McpLogRespVO();
        confirmedMealLog.setBizType("MEAL_RECORD");
        confirmedMealLog.setBizId(202L);

        McpLogBizStatusResolver resolver = new McpLogBizStatusResolver(jdbcTemplate);
        resolver.enrich(List.of(presentConstructionLog, deletedConstructionLog, draftMealLog, confirmedMealLog));

        assertThat(presentConstructionLog.getCurrentBizStatus()).isNull();
        assertThat(presentConstructionLog.getCurrentBizStatusLabel()).isEqualTo("已保存");
        assertThat(presentConstructionLog.getCurrentBizStatusColor()).isEqualTo("success");

        assertThat(deletedConstructionLog.getCurrentBizStatus()).isNull();
        assertThat(deletedConstructionLog.getCurrentBizStatusLabel()).isEqualTo("已删除");
        assertThat(deletedConstructionLog.getCurrentBizStatusColor()).isEqualTo("default");

        assertThat(draftMealLog.getCurrentBizStatus()).isEqualTo(0);
        assertThat(draftMealLog.getCurrentBizStatusLabel()).isEqualTo("草稿");
        assertThat(draftMealLog.getCurrentBizStatusColor()).isEqualTo("default");

        assertThat(confirmedMealLog.getCurrentBizStatus()).isEqualTo(10);
        assertThat(confirmedMealLog.getCurrentBizStatusLabel()).isEqualTo("已入应付");
        assertThat(confirmedMealLog.getCurrentBizStatusColor()).isEqualTo("success");
    }

}
