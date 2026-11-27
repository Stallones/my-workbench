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
            }
            return null;
        }).when(jdbcTemplate).query(anyString(), any(RowCallbackHandler.class), any(Object[].class));

        McpLogRespVO purchaseLog = new McpLogRespVO();
        purchaseLog.setBizType("PURCHASE_IN");
        purchaseLog.setBizId(19L);

        McpLogRespVO workerLog = new McpLogRespVO();
        workerLog.setBizType("WORKER");
        workerLog.setBizId(31L);

        McpLogRespVO deletedLog = new McpLogRespVO();
        deletedLog.setBizType("PURCHASE_IN");
        deletedLog.setBizId(999L);

        McpLogBizStatusResolver resolver = new McpLogBizStatusResolver(jdbcTemplate);
        resolver.enrich(List.of(purchaseLog, workerLog, deletedLog));

        assertThat(purchaseLog.getCurrentBizStatus()).isEqualTo(20);
        assertThat(purchaseLog.getCurrentBizStatusLabel()).isEqualTo("已审核入库");
        assertThat(purchaseLog.getCurrentBizStatusColor()).isEqualTo("success");

        assertThat(workerLog.getCurrentBizStatus()).isEqualTo(20);
        assertThat(workerLog.getCurrentBizStatusLabel()).isEqualTo("停用");
        assertThat(workerLog.getCurrentBizStatusColor()).isEqualTo("warning");

        assertThat(deletedLog.getCurrentBizStatus()).isNull();
        assertThat(deletedLog.getCurrentBizStatusLabel()).isEqualTo("已删除");
        assertThat(deletedLog.getCurrentBizStatusColor()).isEqualTo("default");
    }

}
