package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.*;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.*;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Group B：劳务与每日打卡 MCP 工具（目标 1：打卡合照直传原图不识图 + 缺勤/加班快速记工）
 */
@Component
@RequiredArgsConstructor
public class LaborCheckInTool {

    private static final List<String> ALIAS_PREFIXES = List.of("老", "小", "大", "阿");

    private final ErpWorkLogService workLogService;
    private final ErpAiMemoryService memoryService;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckInOverride {
        private Long workerId;
        private String workerName;
        private String attendanceType;
        private BigDecimal normalHours;
        private BigDecimal overtimeHours;
        private BigDecimal overtimeMultiplier;
        private BigDecimal dailyWage;
        private String remark;
    }

    @Tool(name = "erp_get_checkin_candidates",
            description = "获取指定项目在某日的每日签到候选工人列表及当日记工单状态。")
    @McpAudit(toolName = "erp_get_checkin_candidates", module = "LABOR", actionType = "READ", bizType = "WORK_LOG")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public McpToolResult erpGetCheckinCandidates(
            @ToolParam(description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "记工日期（yyyy-MM-dd），留空默认今天") String workDate) {
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        LocalDate date = McpToolSupport.parseDate(workDate, LocalDate.now());
        McpAuditContext.setProjectId(projectId);

        List<WorkLogCheckInCandidateRespVO> candidates = workLogService.getCheckInCandidates(projectId, date);
        WorkLogRespVO existing = workLogService.getWorkLogByDate(projectId, date);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", projectId);
        data.put("workDate", date.toString());
        data.put("totalCandidates", candidates != null ? candidates.size() : 0);
        data.put("candidates", candidates != null ? candidates : Collections.emptyList());
        if (existing != null) {
            data.put("existingWorkLog", Map.of(
                    "id", existing.getId(),
                    "no", StrUtil.nullToEmpty(existing.getNo()),
                    "status", existing.getStatus(),
                    "weather", StrUtil.nullToEmpty(existing.getWeather()),
                    "totalAmount", existing.getTotalAmount() != null ? existing.getTotalAmount() : BigDecimal.ZERO
            ));
            McpAuditContext.setBizRef(DocumentBizTypeConstants.WORK_LOG, existing.getId(), existing.getNo());
        }
        return McpToolResult.ok(
                "项目 " + projectId + " 在 " + date + " 共有 " + (candidates != null ? candidates.size() : 0) + " 名候选工人",
                data);
    }

    @Tool(name = "erp_submit_daily_checkin",
            description = "提交每日打卡记工单（status=5 待确认）。严禁对打卡合照调用视觉模型算人头，仅将原图路径直接挂载为 WORK_LOG 附件；未在缺勤列表的候选工人默认按全天出勤（9小时）提交。")
    @McpAudit(toolName = "erp_submit_daily_checkin", module = "LABOR", actionType = "WRITE", bizType = "WORK_LOG")
    @PreAuthorize("@ss.hasAnyPermissions('erp:work-log:create', 'erp:work-log:update')")
    public McpToolResult erpSubmitDailyCheckin(
            @ToolParam(description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "记工日期（yyyy-MM-dd），留空默认今天") String workDate,
            @ToolParam(required = false, description = "缺勤/请假工人姓名或别名列表") List<String> absentNames,
            @ToolParam(required = false, description = "特殊工时/加班/半天覆盖明细列表") List<CheckInOverride> overrides,
            @ToolParam(required = false, description = "天气") String weather,
            @ToolParam(required = false, description = "备注") String remark,
            @ToolParam(required = false, description = "本地打卡合照路径列表（不识图，直接安全入库挂载）") List<String> photoPaths,
            @ToolParam(required = false, description = "可选幂等键") String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_submit_daily_checkin", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        LocalDate date = McpToolSupport.parseDate(workDate, LocalDate.now());
        McpAuditContext.setProjectId(projectId);

        List<WorkLogCheckInCandidateRespVO> candidates = workLogService.getCheckInCandidates(projectId, date);
        if (CollUtil.isEmpty(candidates)) {
            return McpToolResult.validationError("项目 " + projectId + " 在 " + date + " 无可签到的在职工人");
        }

        Map<Long, WorkLogCheckInCandidateRespVO> candidateById = new LinkedHashMap<>();
        for (WorkLogCheckInCandidateRespVO candidate : candidates) {
            candidateById.put(candidate.getWorkerId(), candidate);
        }

        // 加载项目记忆 + 全局记忆以辅助人名消歧（只读，不主动写记忆）
        List<MemoryMarkdownEngine.MemoryTableRow> memoryRows = loadWorkerMemoryRows(projectId);

        // 1. 解析缺勤名单与特殊工日覆盖，遇到 0 命中或 >1 命中立即返回 AMBIGUOUS，不落库
        Set<Long> absentWorkerIds = new LinkedHashSet<>();
        if (CollUtil.isNotEmpty(absentNames)) {
            for (String rawName : absentNames) {
                if (StrUtil.isBlank(rawName)) {
                    continue;
                }
                List<WorkLogCheckInCandidateRespVO> matched = matchCandidates(rawName.trim(), candidates, memoryRows);
                if (matched.size() != 1) {
                    return buildAmbiguousResult("缺勤人名「" + rawName.trim() + "」", matched, candidates);
                }
                absentWorkerIds.add(matched.get(0).getWorkerId());
            }
        }

        Map<Long, CheckInOverride> overrideByWorkerId = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(overrides)) {
            for (CheckInOverride override : overrides) {
                if (override == null) {
                    continue;
                }
                Long resolvedId = override.getWorkerId();
                if (resolvedId != null) {
                    if (!candidateById.containsKey(resolvedId)) {
                        return McpToolResult.validationError("覆盖明细中的工人编号(" + resolvedId + ")不在当日可签到候选人中");
                    }
                } else {
                    if (StrUtil.isBlank(override.getWorkerName())) {
                        return McpToolResult.validationError("覆盖明细必须提供 workerId 或 workerName");
                    }
                    String rawName = override.getWorkerName().trim();
                    List<WorkLogCheckInCandidateRespVO> matched = matchCandidates(rawName, candidates, memoryRows);
                    if (matched.size() != 1) {
                        return buildAmbiguousResult("工人「" + rawName + "」", matched, candidates);
                    }
                    resolvedId = matched.get(0).getWorkerId();
                }
                overrideByWorkerId.put(resolvedId, override);
            }
        }

        // 2. 严禁识图：仅安全读取本地原图入库并挂载到 WORK_LOG 附件
        List<McpMediaIngestService.IngestedMedia> ingestedPhotos = mediaIngestService.ingestBatch(
                photoPaths, DocumentBizTypeConstants.WORK_LOG);
        List<WorkLogAttachmentSaveReqVO> attachments = null;
        if (CollUtil.isNotEmpty(ingestedPhotos)) {
            attachments = new ArrayList<>(ingestedPhotos.size());
            for (McpMediaIngestService.IngestedMedia media : ingestedPhotos) {
                WorkLogAttachmentSaveReqVO att = new WorkLogAttachmentSaveReqVO();
                att.setFileId(media.getFileId());
                att.setFileUrl(media.getFileUrl());
                att.setFileName(media.getFileName());
                att.setFileSize(media.getFileSize());
                attachments.add(att);
            }
        }

        // 3. 组装全体候选工人记工明细（未缺勤默认 FULL，由 ErpWorkLogServiceImpl 按 9 小时核算）
        List<WorkLogItemSaveReqVO> items = new ArrayList<>(candidates.size());
        int fullCount = 0;
        int leaveCount = 0;
        int overtimeCount = 0;
        for (WorkLogCheckInCandidateRespVO candidate : candidates) {
            Long workerId = candidate.getWorkerId();
            WorkLogItemSaveReqVO item = new WorkLogItemSaveReqVO();
            item.setWorkerId(workerId);
            item.setWorkTypeId(candidate.getWorkTypeId());

            CheckInOverride override = overrideByWorkerId.get(workerId);
            if (absentWorkerIds.contains(workerId) && override == null) {
                item.setAttendanceType(AttendanceTypeEnum.LEAVE.getType());
                item.setNormalHours(BigDecimal.ZERO);
                item.setOvertimeHours(BigDecimal.ZERO);
                item.setOvertimeMultiplier(BigDecimal.ONE);
                leaveCount++;
            } else if (override != null) {
                String attType = StrUtil.isNotBlank(override.getAttendanceType())
                        ? override.getAttendanceType().trim().toUpperCase(Locale.ROOT)
                        : AttendanceTypeEnum.FULL.getType();
                item.setAttendanceType(attType);
                item.setNormalHours(override.getNormalHours());
                item.setOvertimeHours(override.getOvertimeHours() != null ? override.getOvertimeHours() : BigDecimal.ZERO);
                item.setOvertimeMultiplier(override.getOvertimeMultiplier());
                item.setDailyWage(override.getDailyWage());
                item.setRemark(override.getRemark());
                if (AttendanceTypeEnum.LEAVE.getType().equals(attType)) {
                    leaveCount++;
                } else {
                    fullCount++;
                    if (item.getOvertimeHours() != null && item.getOvertimeHours().signum() > 0) {
                        overtimeCount++;
                    }
                }
            } else {
                item.setAttendanceType(AttendanceTypeEnum.FULL.getType());
                item.setOvertimeHours(BigDecimal.ZERO);
                fullCount++;
            }
            items.add(item);
        }

        // 4. 调用 saveAndLockWorkLog 生成 status=5（待确认）记工单
        WorkLogSaveReqVO saveReqVO = new WorkLogSaveReqVO();
        saveReqVO.setProjectId(projectId);
        saveReqVO.setWorkDate(date);
        saveReqVO.setWeather(StrUtil.trimToNull(weather));
        saveReqVO.setRemark(StrUtil.trimToNull(remark));
        saveReqVO.setItems(items);
        saveReqVO.setAttachments(attachments);

        Long workLogId = workLogService.saveAndLockWorkLog(saveReqVO);
        WorkLogRespVO savedLog = workLogService.getWorkLog(workLogId);
        String workLogNo = savedLog != null ? StrUtil.nullToEmpty(savedLog.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.WORK_LOG, workLogId, workLogNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.WORK_LOG, workLogId, workLogNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("workLogId", workLogId);
        data.put("workLogNo", workLogNo);
        data.put("status", savedLog != null ? savedLog.getStatus() : 5);
        data.put("workDate", date.toString());
        data.put("totalWorkers", items.size());
        data.put("attendedCount", fullCount);
        data.put("leaveCount", leaveCount);
        data.put("overtimeCount", overtimeCount);
        data.put("totalAmount", savedLog != null ? savedLog.getTotalAmount() : null);
        data.put("photoCount", ingestedPhotos.size());
        data.put("mediaUrls", ingestedPhotos.stream().map(McpMediaIngestService.IngestedMedia::getFileUrl).toList());

        McpToolResult result = McpToolResult.ok(
                String.format("已提交 %s 打卡记工单（%s，共 %d 人：出勤 %d 人、请假 %d 人、加班 %d 人，挂载原图 %d 张，状态待确认）",
                        date, StrUtil.blankToDefault(workLogNo, "#" + workLogId),
                        items.size(), fullCount, leaveCount, overtimeCount, ingestedPhotos.size()),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_submit_daily_checkin", idempotencyKey, result);
    }

    @Tool(name = "erp_query_work_logs",
            description = "按项目、日期范围或工人编号查询每日记工单与工人考勤工时记录。")
    @McpAudit(toolName = "erp_query_work_logs", module = "LABOR", actionType = "READ", bizType = "WORK_LOG")
    @PreAuthorize("@ss.hasPermission('erp:work-log:query')")
    public McpToolResult erpQueryWorkLogs(
            @ToolParam(required = false, description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "开始日期（yyyy-MM-dd）") String startDate,
            @ToolParam(required = false, description = "结束日期（yyyy-MM-dd）") String endDate,
            @ToolParam(required = false, description = "工人编号（传入时返回该工人明细列表）") Long workerId) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);

        Map<String, Object> data = new LinkedHashMap<>();
        if (workerId != null) {
            Set<Long> projectLogIds = null;
            if (projectId != null) {
                WorkLogPageReqVO logPageReq = new WorkLogPageReqVO();
                logPageReq.setProjectId(projectId);
                if (start != null || end != null) {
                    logPageReq.setWorkDateRange(new LocalDate[]{
                            start != null ? start : LocalDate.of(2000, 1, 1),
                            end != null ? end : LocalDate.of(2099, 12, 31)
                    });
                }
                logPageReq.setPageNo(1);
                logPageReq.setPageSize(100);
                PageResult<WorkLogRespVO> logPage = workLogService.getWorkLogPage(logPageReq);
                projectLogIds = new HashSet<>();
                if (logPage != null && CollUtil.isNotEmpty(logPage.getList())) {
                    for (WorkLogRespVO wl : logPage.getList()) {
                        projectLogIds.add(wl.getId());
                    }
                }
            }
            WorkLogItemPageReqVO itemReq = new WorkLogItemPageReqVO();
            itemReq.setWorkerId(workerId);
            itemReq.setPageNo(1);
            itemReq.setPageSize(50);
            PageResult<WorkLogItemRespVO> itemPage = workLogService.getWorkLogItemPage(itemReq);
            final Set<Long> allowedLogIds = projectLogIds;
            List<WorkLogItemRespVO> filtered = itemPage != null && CollUtil.isNotEmpty(itemPage.getList())
                    ? itemPage.getList().stream().filter(it -> {
                if (allowedLogIds != null && !allowedLogIds.contains(it.getLogId())) {
                    return false;
                }
                if (start != null && it.getWorkDate() != null && it.getWorkDate().isBefore(start)) {
                    return false;
                }
                if (end != null && it.getWorkDate() != null && it.getWorkDate().isAfter(end)) {
                    return false;
                }
                return true;
            }).toList()
                    : Collections.emptyList();
            data.put("workerId", workerId);
            data.put("items", filtered);
            data.put("total", filtered.size());
            return McpToolResult.ok("查询到工人 " + workerId + " 的记工明细共 " + filtered.size() + " 条", data);
        }

        WorkLogPageReqVO req = new WorkLogPageReqVO();
        req.setProjectId(projectId);
        if (start != null || end != null) {
            req.setWorkDateRange(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        req.setPageNo(1);
        req.setPageSize(30);
        PageResult<WorkLogRespVO> page = workLogService.getWorkLogPage(req);
        long total = page != null && page.getTotal() != null ? page.getTotal() : 0L;
        data.put("total", total);
        data.put("list", page != null ? page.getList() : Collections.emptyList());
        return McpToolResult.ok("查询到记工单共 " + total + " 条", data);
    }

    private List<MemoryMarkdownEngine.MemoryTableRow> loadWorkerMemoryRows(Long projectId) {
        List<MemoryMarkdownEngine.MemoryTableRow> rows = new ArrayList<>();
        AiMemoryContentRespVO projectDoc = safeReadMemory("project-" + projectId);
        if (projectDoc != null && CollUtil.isNotEmpty(projectDoc.getSection1Rows())) {
            rows.addAll(projectDoc.getSection1Rows());
        }
        AiMemoryContentRespVO globalDoc = safeReadMemory(MemoryMarkdownEngine.SCOPE_GLOBAL);
        if (globalDoc != null && CollUtil.isNotEmpty(globalDoc.getSection1Rows())) {
            rows.addAll(globalDoc.getSection1Rows());
        }
        return rows;
    }

    private AiMemoryContentRespVO safeReadMemory(String scope) {
        try {
            return memoryService.getContent(scope);
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<WorkLogCheckInCandidateRespVO> matchCandidates(String rawName,
                                                                List<WorkLogCheckInCandidateRespVO> candidates,
                                                                List<MemoryMarkdownEngine.MemoryTableRow> memoryRows) {
        // 1. 先查项目+全局记忆精确别名映射
        for (MemoryMarkdownEngine.MemoryTableRow row : memoryRows) {
            if (StrUtil.isNotBlank(row.getType()) && !"WORKER".equalsIgnoreCase(row.getType().trim())) {
                continue;
            }
            if (!StrUtil.equalsIgnoreCase(StrUtil.trim(row.getKey()), rawName)) {
                continue;
            }
            Long targetId = McpToolSupport.toLong(row.getTargetId());
            if (targetId != null) {
                List<WorkLogCheckInCandidateRespVO> byId = candidates.stream()
                        .filter(c -> Objects.equals(c.getWorkerId(), targetId))
                        .toList();
                if (byId.size() == 1) {
                    return byId;
                }
            }
            if (StrUtil.isNotBlank(row.getStandardName())) {
                List<WorkLogCheckInCandidateRespVO> byStdName = candidates.stream()
                        .filter(c -> StrUtil.equalsIgnoreCase(c.getWorkerName(), row.getStandardName().trim()))
                        .toList();
                if (byStdName.size() == 1) {
                    return byStdName;
                }
            }
        }

        // 2. 精确姓名匹配
        List<WorkLogCheckInCandidateRespVO> exact = candidates.stream()
                .filter(c -> StrUtil.equalsIgnoreCase(c.getWorkerName(), rawName))
                .toList();
        if (!exact.isEmpty()) {
            return exact;
        }

        // 3. 子串包含匹配
        List<WorkLogCheckInCandidateRespVO> fuzzy = candidates.stream()
                .filter(c -> c.getWorkerName() != null && c.getWorkerName().contains(rawName))
                .toList();
        if (!fuzzy.isEmpty()) {
            return fuzzy;
        }

        // 4. 常见称谓前缀匹配（如“老王” -> 匹配姓“王”的候选工人以触发消歧）
        for (String prefix : ALIAS_PREFIXES) {
            if (rawName.startsWith(prefix) && rawName.length() > prefix.length()) {
                String stem = rawName.substring(prefix.length());
                List<WorkLogCheckInCandidateRespVO> stemMatched = candidates.stream()
                        .filter(c -> c.getWorkerName() != null && c.getWorkerName().contains(stem))
                        .toList();
                if (!stemMatched.isEmpty()) {
                    return stemMatched;
                }
            }
        }
        return Collections.emptyList();
    }

    private McpToolResult buildAmbiguousResult(String label,
                                               List<WorkLogCheckInCandidateRespVO> matched,
                                               List<WorkLogCheckInCandidateRespVO> allCandidates) {
        List<WorkLogCheckInCandidateRespVO> list = CollUtil.isNotEmpty(matched) ? matched : allCandidates;
        List<Map<String, Object>> candidateItems = list.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("workerId", c.getWorkerId());
            m.put("workerNo", c.getWorkerNo());
            m.put("workerName", c.getWorkerName());
            m.put("workTypeName", StrUtil.nullToEmpty(c.getWorkTypeName()));
            return m;
        }).toList();
        String msg = CollUtil.isEmpty(matched)
                ? label + "未匹配到在职工人，请确认具体姓名后重试（本次未落库）"
                : label + "匹配到 " + matched.size() + " 位候选工人，请向用户确认具体人选（本次未落库）";
        return McpToolResult.ambiguous(msg, candidateItems);
    }

}
