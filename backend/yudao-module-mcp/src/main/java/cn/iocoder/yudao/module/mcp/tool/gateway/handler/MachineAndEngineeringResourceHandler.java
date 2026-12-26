package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogWeatherEnum;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.MachineAndEngineeringTool;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 机械台班、工程计量/签证与施工日志资源处理器（MACHINE_SHIFT / DAILY_MEASURE / CHANGE_ORDER / CONSTRUCTION_LOG）
 */
@Component
@RequiredArgsConstructor
public class MachineAndEngineeringResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of(
            "MACHINE_SHIFT", "DAILY_MEASURE", "CHANGE_ORDER", "CONSTRUCTION_LOG");
    private static final Set<String> WRITABLE = Set.of(
            "MACHINE_SHIFT", "DAILY_MEASURE", "CHANGE_ORDER", "CONSTRUCTION_LOG");

    private final MachineAndEngineeringTool machineAndEngineeringTool;
    private final ObjectMapper objectMapper;

    @Override
    public Set<String> readableResources() {
        return READABLE;
    }

    @Override
    public Set<String> writableResources() {
        return WRITABLE;
    }

    @Override
    public McpToolResult query(String resource,
                               Long projectId,
                               Map<String, Object> filters,
                               Integer pageNo,
                               Integer pageSize) {
        return switch (resource) {
            case "MACHINE_SHIFT" -> machineAndEngineeringTool.erpQueryMachineShifts(
                    projectId,
                    McpToolSupport.toLong(filters.get("machineId")),
                    McpToolSupport.toLong(filters.get("supplierId")),
                    McpToolSupport.toLong(filters.get("contractId")),
                    McpToolSupport.toStr(filters.get("periodYm")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toBoolean(filters.get("settled")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "DAILY_MEASURE" -> machineAndEngineeringTool.erpQueryDailyMeasures(
                    projectId,
                    McpToolSupport.toLong(filters.get("contractId")),
                    McpToolSupport.toLong(filters.get("warehouseId")),
                    McpToolSupport.toStr(filters.get("keyword")),
                    McpToolSupport.toStr(filters.get("periodYm")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toBoolean(filters.get("measured")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "CHANGE_ORDER" -> machineAndEngineeringTool.erpQueryChangeOrders(
                    projectId,
                    McpToolSupport.toLong(filters.get("contractId")),
                    McpToolSupport.toStr(filters.get("keyword")),
                    McpToolSupport.toStr(filters.get("title")),
                    McpToolSupport.toStr(filters.get("changeType")),
                    McpToolSupport.toStr(filters.get("periodYm")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toBoolean(filters.get("measured")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "CONSTRUCTION_LOG" -> machineAndEngineeringTool.erpQueryConstructionLogs(
                    projectId,
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    McpToolSupport.toStr(filters.get("logNo")),
                    McpToolSupport.toStr(filters.get("keyword")),
                    pageNo,
                    pageSize);
            default -> McpToolResult.validationError("未实现的查询资源：" + resource);
        };
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        switch (resource) {
            case "MACHINE_SHIFT" -> {
                BigDecimal shiftDays = McpToolSupport.toBigDecimal(row.get("shiftDays"));
                if (shiftDays == null || shiftDays.compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("台班天数 shiftDays 必须大于 0");
                }
            }
            case "DAILY_MEASURE" -> {
                List<MachineAndEngineeringTool.DailyMeasureLineItem> items = McpGatewayPayloadSupport.convertList(
                        objectMapper,
                        row.get("items"),
                        new TypeReference<List<MachineAndEngineeringTool.DailyMeasureLineItem>>() {});
                if (CollUtil.isEmpty(items)) {
                    errors.add("计量明细 items 不能为空");
                } else {
                    for (int i = 0; i < items.size(); i++) {
                        MachineAndEngineeringTool.DailyMeasureLineItem item = items.get(i);
                        if (item == null || item.getQuantity() == null || item.getQuantity().signum() <= 0) {
                            errors.add("第 " + (i + 1) + " 行计量工程量 quantity 必须大于 0");
                        }
                    }
                }
            }
            case "CONSTRUCTION_LOG" -> {
                if ("CREATE".equals(rowAction) && defaultProjectId == null && McpToolSupport.toLong(row.get("projectId")) == null) {
                    errors.add("施工日志需要提供 projectId");
                }
                List<String> weatherTypes = McpGatewayPayloadSupport.toStringList(row.get("weatherTypes"));
                if (CollUtil.isNotEmpty(weatherTypes)) {
                    for (String w : weatherTypes) {
                        if (ConstructionLogWeatherEnum.of(w) == null) {
                            errors.add("不合法的天气类型：" + w + "（仅支持 SUNNY/CLOUDY/RAINY/SNOWY）");
                        }
                    }
                }
            }
            default -> {
            }
        }
        return errors;
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        return switch (resource) {
            case "MACHINE_SHIFT" -> {
                MachineAndEngineeringTool.MachineShiftLineItem lineItem =
                        objectMapper.convertValue(row, MachineAndEngineeringTool.MachineShiftLineItem.class);
                if (lineItem.getProjectId() == null) {
                    lineItem.setProjectId(effectiveProjectId);
                }
                yield machineAndEngineeringTool.erpBatchRecordMachineShifts(
                        lineItem.getProjectId(), lineItem.getWorkDate(), List.of(lineItem), idempotencyKey);
            }
            case "DAILY_MEASURE" -> machineAndEngineeringTool.erpCreateDailyMeasureDraft(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toStr(row.get("measureDate")),
                    McpGatewayPayloadSupport.convertList(
                            objectMapper,
                            row.get("items"),
                            new TypeReference<List<MachineAndEngineeringTool.DailyMeasureLineItem>>() {}),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "CHANGE_ORDER" -> machineAndEngineeringTool.erpCreateChangeOrderDraft(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toStr(row.get("occurDate")),
                    McpToolSupport.toStr(row.get("changeType")),
                    McpToolSupport.toStr(row.get("title")),
                    McpToolSupport.toStr(row.get("workContent")),
                    McpToolSupport.toBigDecimal(row.get("workerCount")),
                    McpToolSupport.toBigDecimal(row.get("workHours")),
                    McpToolSupport.toBigDecimal(row.get("hourlyRate")),
                    McpToolSupport.toBigDecimal(row.get("totalAmount")),
                    McpToolSupport.toStr(row.get("reason")),
                    McpGatewayPayloadSupport.toStringList(row.get("sitePhotoPaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "CONSTRUCTION_LOG" -> "UPDATE".equals(action)
                    ? machineAndEngineeringTool.erpUpdateConstructionLog(
                            McpToolSupport.toLong(row.get("id")),
                            effectiveProjectId,
                            McpToolSupport.toStr(row.get("logDate")),
                            McpToolSupport.toStr(row.get("logNo")),
                            McpToolSupport.toStr(row.get("engineeringName")),
                            McpToolSupport.toStr(row.get("constructionUnit")),
                            McpToolSupport.toInteger(row.get("workerCount")),
                            McpToolSupport.toInteger(row.get("managerCount")),
                            McpToolSupport.toStr(row.get("machineryDesc")),
                            McpGatewayPayloadSupport.toStringList(row.get("weatherTypes")),
                            McpToolSupport.toStr(row.get("tempMin")),
                            McpToolSupport.toStr(row.get("tempMax")),
                            McpToolSupport.toStr(row.get("dailyArrivalText")),
                            McpToolSupport.toStr(row.get("overallProgress")),
                            McpToolSupport.toStr(row.get("todayWorkSummary")),
                            McpToolSupport.toStr(row.get("tomorrowWorkPlan")),
                            McpToolSupport.toStr(row.get("coordinationIssues")),
                            McpToolSupport.toStr(row.get("remark")),
                            idempotencyKey)
                    : machineAndEngineeringTool.erpCreateConstructionLog(
                            effectiveProjectId,
                            McpToolSupport.toStr(row.get("logDate")),
                            McpToolSupport.toStr(row.get("logNo")),
                            McpToolSupport.toStr(row.get("engineeringName")),
                            McpToolSupport.toStr(row.get("constructionUnit")),
                            McpToolSupport.toInteger(row.get("workerCount")),
                            McpToolSupport.toInteger(row.get("managerCount")),
                            McpToolSupport.toStr(row.get("machineryDesc")),
                            McpGatewayPayloadSupport.toStringList(row.get("weatherTypes")),
                            McpToolSupport.toStr(row.get("tempMin")),
                            McpToolSupport.toStr(row.get("tempMax")),
                            McpToolSupport.toStr(row.get("dailyArrivalText")),
                            McpToolSupport.toStr(row.get("overallProgress")),
                            McpToolSupport.toStr(row.get("todayWorkSummary")),
                            McpToolSupport.toStr(row.get("tomorrowWorkPlan")),
                            McpToolSupport.toStr(row.get("coordinationIssues")),
                            McpToolSupport.toStr(row.get("remark")),
                            idempotencyKey);
            default -> McpToolResult.validationError("未实现的写入资源：" + resource);
        };
    }

}
