package cn.iocoder.yudao.module.mcp.service.log;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.controller.admin.log.vo.McpLogRespVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * MCP 审计日志关联业务单据当前状态动态解析器
 *
 * 按 (bizType, bizId) 批量回查主单据当前状态，使审计日志实时反映人工确认/审核/启用的最新进展。
 */
@Component
@Slf4j
public class McpLogBizStatusResolver {

    private record StatusMeta(String label, String color) {
    }

    private record BizTableSpec(String tableName, Map<Integer, StatusMeta> statusMap,
                                boolean hasStatusColumn, StatusMeta defaultPresentMeta) {
        private BizTableSpec(String tableName, Map<Integer, StatusMeta> statusMap) {
            this(tableName, statusMap, true, null);
        }
    }

    private static final Map<String, BizTableSpec> BIZ_TABLE_SPECS = Map.ofEntries(
            Map.entry("PURCHASE_IN", new BizTableSpec("erp_purchase_in", Map.of(
                    10, new StatusMeta("待审核", "processing"),
                    20, new StatusMeta("已审核入库", "success")
            ))),
            Map.entry("PURCHASE_ORDER", new BizTableSpec("erp_purchase_order", Map.of(
                    10, new StatusMeta("待审核", "processing"),
                    20, new StatusMeta("已审核", "success")
            ))),
            Map.entry("WORK_LOG", new BizTableSpec("erp_work_log", Map.of(
                    0, new StatusMeta("草稿", "default"),
                    5, new StatusMeta("待确认", "warning"),
                    10, new StatusMeta("已确认", "success")
            ))),
            Map.entry("REIMBURSE", new BizTableSpec("erp_fin_reimburse", Map.of(
                    0, new StatusMeta("待审批", "processing"),
                    10, new StatusMeta("已审批待付", "warning"),
                    20, new StatusMeta("已付款", "success")
            ))),
            Map.entry("MACHINE_SHIFT", new BizTableSpec("erp_machine_shift", Map.of(
                    0, new StatusMeta("草稿", "default"),
                    10, new StatusMeta("已确认", "success")
            ))),
            Map.entry("CHANGE_ORDER", new BizTableSpec("erp_eng_change_order", Map.of(
                    0, new StatusMeta("草稿", "default"),
                    10, new StatusMeta("已确认", "success")
            ))),
            Map.entry("DAILY_MEASURE", new BizTableSpec("erp_eng_daily_measure", Map.of(
                    0, new StatusMeta("草稿", "default"),
                    10, new StatusMeta("已确认", "success")
            ))),
            Map.entry("WORKER", new BizTableSpec("erp_worker", Map.of(
                    0, new StatusMeta("在职", "success"),
                    10, new StatusMeta("退场", "default"),
                    20, new StatusMeta("停用", "warning")
            ))),
            Map.entry("SUPPLIER", new BizTableSpec("erp_supplier", Map.of(
                    0, new StatusMeta("启用", "success"),
                    1, new StatusMeta("停用", "warning")
            ))),
            Map.entry("CATALOG", new BizTableSpec("erp_purchase_catalog", Map.of(
                    0, new StatusMeta("启用", "success"),
                    1, new StatusMeta("停用", "warning")
            ))),
            Map.entry("MACHINE", new BizTableSpec("erp_machine", Map.of(
                    0, new StatusMeta("启用", "success"),
                    1, new StatusMeta("停用", "warning")
            ))),
            Map.entry("TEAM", new BizTableSpec("erp_team", Map.of(
                    0, new StatusMeta("启用", "success"),
                    20, new StatusMeta("停用", "warning")
            ))),
            Map.entry("OWNER_SUPPLIED_IN", new BizTableSpec("erp_stock_in", Map.of(
                    10, new StatusMeta("待审核", "processing"),
                    20, new StatusMeta("已审核入库", "success")
            ))),
            Map.entry("OWNER_RETURN", new BizTableSpec("erp_stock_out", Map.of(
                    10, new StatusMeta("待审核", "processing"),
                    20, new StatusMeta("已审核出库", "success")
            ))),
            Map.entry("CONSTRUCTION_LOG", new BizTableSpec("erp_construction_log", Map.of(),
                    false, new StatusMeta("已保存", "success"))),
            Map.entry("MEAL_RECORD", new BizTableSpec("erp_meal_record", Map.of(
                    0, new StatusMeta("草稿", "default"),
                    10, new StatusMeta("已入应付", "success")
            )))
    );

    private final JdbcTemplate jdbcTemplate;

    public McpLogBizStatusResolver(@Autowired(required = false) @Nullable JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void enrich(McpLogRespVO vo) {
        if (vo == null) {
            return;
        }
        enrich(Collections.singletonList(vo));
    }

    public void enrich(List<McpLogRespVO> logs) {
        if (CollUtil.isEmpty(logs) || jdbcTemplate == null) {
            return;
        }

        Map<String, Set<Long>> idsByType = new LinkedHashMap<>();
        for (McpLogRespVO logVO : logs) {
            if (logVO == null || logVO.getBizId() == null || StrUtil.isBlank(logVO.getBizType())) {
                continue;
            }
            String bizType = logVO.getBizType().trim().toUpperCase(Locale.ROOT);
            if (!BIZ_TABLE_SPECS.containsKey(bizType)) {
                continue;
            }
            idsByType.computeIfAbsent(bizType, k -> new LinkedHashSet<>()).add(logVO.getBizId());
        }
        if (idsByType.isEmpty()) {
            return;
        }

        Map<String, Map<Long, Integer>> fetchedStatuses = new HashMap<>();
        for (Map.Entry<String, Set<Long>> entry : idsByType.entrySet()) {
            String bizType = entry.getKey();
            BizTableSpec spec = BIZ_TABLE_SPECS.get(bizType);
            Set<Long> ids = entry.getValue();
            if (spec == null || CollUtil.isEmpty(ids)) {
                continue;
            }
            fetchedStatuses.put(bizType, queryStatusesByIds(spec, ids));
        }

        for (McpLogRespVO logVO : logs) {
            if (logVO == null || logVO.getBizId() == null || StrUtil.isBlank(logVO.getBizType())) {
                continue;
            }
            String bizType = logVO.getBizType().trim().toUpperCase(Locale.ROOT);
            BizTableSpec spec = BIZ_TABLE_SPECS.get(bizType);
            if (spec == null) {
                continue;
            }
            Map<Long, Integer> idStatusMap = fetchedStatuses.get(bizType);
            if (idStatusMap == null) {
                continue;
            }
            if (!idStatusMap.containsKey(logVO.getBizId())) {
                logVO.setCurrentBizStatusLabel("已删除");
                logVO.setCurrentBizStatusColor("default");
                continue;
            }
            if (!spec.hasStatusColumn()) {
                logVO.setCurrentBizStatus(null);
                if (spec.defaultPresentMeta() != null) {
                    logVO.setCurrentBizStatusLabel(spec.defaultPresentMeta().label());
                    logVO.setCurrentBizStatusColor(spec.defaultPresentMeta().color());
                }
                continue;
            }
            Integer status = idStatusMap.get(logVO.getBizId());
            logVO.setCurrentBizStatus(status);
            StatusMeta meta = status != null ? spec.statusMap().get(status) : null;
            if (meta != null) {
                logVO.setCurrentBizStatusLabel(meta.label());
                logVO.setCurrentBizStatusColor(meta.color());
            } else if (status != null) {
                logVO.setCurrentBizStatusLabel("状态:" + status);
                logVO.setCurrentBizStatusColor("default");
            }
        }
    }

    private Map<Long, Integer> queryStatusesByIds(BizTableSpec spec, Set<Long> ids) {
        String tableName = spec.tableName();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = spec.hasStatusColumn()
                ? "SELECT id, status FROM " + tableName + " WHERE deleted = 0 AND id IN (" + placeholders + ")"
                : "SELECT id FROM " + tableName + " WHERE deleted = 0 AND id IN (" + placeholders + ")";
        try {
            Map<Long, Integer> result = new HashMap<>();
            jdbcTemplate.query(sql, rs -> {
                long id = rs.getLong("id");
                if (spec.hasStatusColumn()) {
                    Object rawStatus = rs.getObject("status");
                    Integer status = rawStatus instanceof Number num ? num.intValue() : null;
                    result.put(id, status);
                } else {
                    result.put(id, null);
                }
            }, ids.toArray());
            return result;
        } catch (Exception ex) {
            log.warn("[McpLogBizStatusResolver][table={}] 查询业务单据最新状态失败: {}", tableName, ex.getMessage());
            return Collections.emptyMap();
        }
    }

}
