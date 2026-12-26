package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerReturnSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockOutDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Group D：甲供入库与甲供退回 MCP 工具
 */
@Component
@RequiredArgsConstructor
public class OwnerSuppliedTool {

    static final String BIZ_TYPE_OWNER_SUPPLIED_IN = "OWNER_SUPPLIED_IN";
    static final String BIZ_TYPE_OWNER_RETURN = "OWNER_RETURN";

    private final ErpOwnerSuppliedInService ownerSuppliedInService;
    private final ErpOwnerReturnService ownerReturnService;
    private final ErpPricingItemService pricingItemService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpFinAttachmentMapper finAttachmentMapper;
    private final ErpAiMemoryService memoryService;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerSuppliedLineItem {
        private Long pricingItemId;
        private String pricingKeyword;
        private BigDecimal count;
        private String positionNo;
        private String qualityCertStatus;
        private Boolean strikethrough;
        private String changeNote;
        private String remark;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnerReturnLineItem {
        private Long pricingItemId;
        private String pricingKeyword;
        private Long batchItemId;
        private BigDecimal count;
        private String remark;
    }

    public McpToolResult erpQueryOwnerSuppliedIns(
            Long projectId,
            String keyword,
            Long warehouseId,
            Long customerId,
            Integer status,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        ErpOwnerSuppliedInPageReqVO req = new ErpOwnerSuppliedInPageReqVO();
        req.setProjectId(projectId);
        req.setNo(StrUtil.trimToNull(keyword));
        req.setWarehouseId(warehouseId);
        req.setCustomerId(customerId);
        req.setStatus(status);
        req.setInTime(parseDateTimeRange(startDate, endDate));
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<ErpStockInDO> resultPage = ownerSuppliedInService.getOwnerSuppliedInPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<ErpStockInDO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到甲供入库单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpQueryOwnerReturns(
            Long projectId,
            String keyword,
            Long warehouseId,
            Long customerId,
            Integer status,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        ErpOwnerReturnPageReqVO req = new ErpOwnerReturnPageReqVO();
        req.setProjectId(projectId);
        req.setNo(StrUtil.trimToNull(keyword));
        req.setWarehouseId(warehouseId);
        req.setCustomerId(customerId);
        req.setStatus(status);
        req.setOutTime(parseDateTimeRange(startDate, endDate));
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<ErpStockOutDO> resultPage = ownerReturnService.getOwnerReturnPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<ErpStockOutDO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到甲供退回单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    private static LocalDateTime[] parseDateTimeRange(String startDate, String endDate) {
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start == null && end == null) {
            return null;
        }
        LocalDateTime startDt = (start != null ? start : LocalDate.of(2000, 1, 1)).atStartOfDay();
        LocalDateTime endDt = (end != null ? end : LocalDate.of(2099, 12, 31)).atTime(23, 59, 59);
        return new LocalDateTime[]{startDt, endDt};
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCreateOwnerSuppliedIn(
            Long projectId,
            Long contractId,
            Long warehouseId,
            Long customerId,
            String inTime,
            String arrivalDate,
            String truckNo,
            List<OwnerSuppliedLineItem> items,
            List<String> proofImagePaths,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_create_owner_supplied_in", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (CollUtil.isEmpty(items)) {
            return McpToolResult.validationError("甲供入库明细 items 不能为空");
        }
        McpAuditContext.setProjectId(projectId);

        Long resolvedWarehouseId = resolveWarehouseId(projectWarehouseMapper, projectId, warehouseId);
        if (resolvedWarehouseId == null) {
            return McpToolResult.validationError("未指定现场仓编号 warehouseId 且项目下无默认现场仓");
        }
        LocalDateTime parsedInTime = McpToolSupport.parseDateTime(inTime, LocalDateTime.now());
        LocalDate parsedArrivalDate = McpToolSupport.parseDate(arrivalDate, null);

        List<ErpOwnerSuppliedInSaveReqVO.Item> reqItems = new ArrayList<>(items.size());
        BigDecimal totalCount = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            OwnerSuppliedLineItem line = items.get(i);
            int lineNo = i + 1;
            if (line == null || line.getCount() == null || line.getCount().signum() <= 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行甲供入库数量必须大于 0");
            }
            Long resolvedPricingId = line.getPricingItemId();
            if (resolvedPricingId == null) {
                if (StrUtil.isBlank(line.getPricingKeyword())) {
                    return McpToolResult.validationError("第 " + lineNo + " 行必须提供 pricingItemId 或 pricingKeyword");
                }
                PricingResolveResult resolved = resolvePricingItemByKeyword(
                        memoryService, pricingItemService, projectId, contractId, line.getPricingKeyword(), lineNo);
                if (resolved.errorResult() != null) {
                    return resolved.errorResult();
                }
                resolvedPricingId = resolved.pricingItemId();
            }

            ErpOwnerSuppliedInSaveReqVO.Item item = new ErpOwnerSuppliedInSaveReqVO.Item();
            item.setPricingItemId(resolvedPricingId);
            item.setCount(line.getCount());
            item.setPositionNo(StrUtil.trimToNull(line.getPositionNo()));
            item.setQualityCertStatus(StrUtil.trimToNull(line.getQualityCertStatus()));
            item.setStrikethrough(line.getStrikethrough());
            item.setChangeNote(StrUtil.trimToNull(line.getChangeNote()));
            item.setRemark(StrUtil.trimToNull(line.getRemark()));
            reqItems.add(item);
            totalCount = totalCount.add(line.getCount());
        }

        // 校验全部通过后再入库媒体，避免校验失败产生孤儿文件
        List<McpMediaIngestService.IngestedMedia> ingestedImages = mediaIngestService.ingestBatch(
                proofImagePaths, BIZ_TYPE_OWNER_SUPPLIED_IN);
        String mainFileUrl = CollUtil.isNotEmpty(ingestedImages) ? ingestedImages.get(0).getFileUrl() : null;

        ErpOwnerSuppliedInSaveReqVO reqVO = new ErpOwnerSuppliedInSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setContractId(contractId);
        reqVO.setWarehouseId(resolvedWarehouseId);
        reqVO.setCustomerId(customerId);
        reqVO.setInTime(parsedInTime);
        reqVO.setArrivalDate(parsedArrivalDate);
        reqVO.setTruckNo(StrUtil.trimToNull(truckNo));
        reqVO.setFileUrl(mainFileUrl);
        reqVO.setRemark(StrUtil.trimToNull(remark));
        reqVO.setItems(reqItems);

        Long id = ownerSuppliedInService.createOwnerSuppliedIn(reqVO);
        saveAttachments(finAttachmentMapper, BIZ_TYPE_OWNER_SUPPLIED_IN, id, ingestedImages);

        ErpStockInDO created = ownerSuppliedInService.getOwnerSuppliedIn(id);
        String no = created != null ? StrUtil.nullToEmpty(created.getNo()) : "";
        McpAuditContext.setBizRef(BIZ_TYPE_OWNER_SUPPLIED_IN, id, no);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(BIZ_TYPE_OWNER_SUPPLIED_IN, id, no);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ownerSuppliedInId", id);
        data.put("no", no);
        data.put("projectId", projectId);
        data.put("contractId", contractId);
        data.put("warehouseId", resolvedWarehouseId);
        data.put("status", created != null ? created.getStatus() : ErpAuditStatus.PROCESS.getStatus());
        data.put("totalCount", created != null && created.getTotalCount() != null ? created.getTotalCount() : totalCount);
        data.put("inTime", parsedInTime.toString());
        data.put("arrivalDate", parsedArrivalDate != null ? parsedArrivalDate.toString() : null);
        data.put("truckNo", StrUtil.trimToNull(truckNo));
        data.put("fileUrl", mainFileUrl);
        data.put("mediaUrls", ingestedImages.stream().map(McpMediaIngestService.IngestedMedia::getFileUrl).toList());
        data.put("itemCount", reqItems.size());

        McpToolResult result = McpToolResult.ok(
                String.format("已创建甲供入库草稿单 %s（共 %d 行，合计数量 %s，附件 %d 张，待审核过账）",
                        StrUtil.blankToDefault(no, "#" + id),
                        reqItems.size(),
                        totalCount.toPlainString(),
                        ingestedImages.size()),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_create_owner_supplied_in", idempotencyKey, result);
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCreateOwnerReturn(
            Long projectId,
            Long contractId,
            Long warehouseId,
            Long customerId,
            String outTime,
            List<OwnerReturnLineItem> items,
            List<String> proofImagePaths,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_create_owner_return", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (CollUtil.isEmpty(items)) {
            return McpToolResult.validationError("甲供退回明细 items 不能为空");
        }
        McpAuditContext.setProjectId(projectId);

        Long resolvedWarehouseId = resolveWarehouseId(projectWarehouseMapper, projectId, warehouseId);
        if (resolvedWarehouseId == null) {
            return McpToolResult.validationError("未指定现场仓编号 warehouseId 且项目下无默认现场仓");
        }
        LocalDateTime parsedOutTime = McpToolSupport.parseDateTime(outTime, LocalDateTime.now());

        List<ErpOwnerReturnSaveReqVO.Item> reqItems = new ArrayList<>(items.size());
        BigDecimal totalCount = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            OwnerReturnLineItem line = items.get(i);
            int lineNo = i + 1;
            if (line == null || line.getCount() == null || line.getCount().signum() <= 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行甲供退回数量必须大于 0");
            }
            Long resolvedPricingId = line.getPricingItemId();
            if (resolvedPricingId == null) {
                if (StrUtil.isBlank(line.getPricingKeyword())) {
                    return McpToolResult.validationError("第 " + lineNo + " 行必须提供 pricingItemId 或 pricingKeyword");
                }
                PricingResolveResult resolved = resolvePricingItemByKeyword(
                        memoryService, pricingItemService, projectId, contractId, line.getPricingKeyword(), lineNo);
                if (resolved.errorResult() != null) {
                    return resolved.errorResult();
                }
                resolvedPricingId = resolved.pricingItemId();
            }

            ErpOwnerReturnSaveReqVO.Item item = new ErpOwnerReturnSaveReqVO.Item();
            item.setPricingItemId(resolvedPricingId);
            item.setBatchItemId(line.getBatchItemId());
            item.setCount(line.getCount());
            item.setRemark(StrUtil.trimToNull(line.getRemark()));
            reqItems.add(item);
            totalCount = totalCount.add(line.getCount());
        }

        // 校验全部通过后再入库媒体，避免产生孤儿文件
        List<McpMediaIngestService.IngestedMedia> ingestedImages = mediaIngestService.ingestBatch(
                proofImagePaths, BIZ_TYPE_OWNER_RETURN);
        String mainFileUrl = CollUtil.isNotEmpty(ingestedImages) ? ingestedImages.get(0).getFileUrl() : null;

        ErpOwnerReturnSaveReqVO reqVO = new ErpOwnerReturnSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setContractId(contractId);
        reqVO.setWarehouseId(resolvedWarehouseId);
        reqVO.setCustomerId(customerId);
        reqVO.setOutTime(parsedOutTime);
        reqVO.setFileUrl(mainFileUrl);
        reqVO.setRemark(StrUtil.trimToNull(remark));
        reqVO.setItems(reqItems);

        Long id = ownerReturnService.createOwnerReturn(reqVO);
        saveAttachments(finAttachmentMapper, BIZ_TYPE_OWNER_RETURN, id, ingestedImages);

        ErpStockOutDO created = ownerReturnService.getOwnerReturn(id);
        String no = created != null ? StrUtil.nullToEmpty(created.getNo()) : "";
        McpAuditContext.setBizRef(BIZ_TYPE_OWNER_RETURN, id, no);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(BIZ_TYPE_OWNER_RETURN, id, no);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ownerReturnId", id);
        data.put("no", no);
        data.put("projectId", projectId);
        data.put("contractId", contractId);
        data.put("warehouseId", resolvedWarehouseId);
        data.put("status", created != null ? created.getStatus() : ErpAuditStatus.PROCESS.getStatus());
        data.put("totalCount", created != null && created.getTotalCount() != null ? created.getTotalCount() : totalCount);
        data.put("outTime", parsedOutTime.toString());
        data.put("fileUrl", mainFileUrl);
        data.put("mediaUrls", ingestedImages.stream().map(McpMediaIngestService.IngestedMedia::getFileUrl).toList());
        data.put("itemCount", reqItems.size());

        McpToolResult result = McpToolResult.ok(
                String.format("已创建甲供退回草稿单 %s（共 %d 行，合计退回数量 %s，附件 %d 张，待审核过账）",
                        StrUtil.blankToDefault(no, "#" + id),
                        reqItems.size(),
                        totalCount.toPlainString(),
                        ingestedImages.size()),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_create_owner_return", idempotencyKey, result);
    }

    static Long resolveWarehouseId(ErpProjectWarehouseMapper projectWarehouseMapper,
                                   Long projectId, Long requestedWarehouseId) {
        if (requestedWarehouseId != null) {
            return requestedWarehouseId;
        }
        if (projectWarehouseMapper == null || projectId == null) {
            return null;
        }
        ErpProjectWarehouseDO def = projectWarehouseMapper.selectDefaultByProjectId(projectId);
        if (def != null) {
            return def.getWarehouseId();
        }
        List<ErpProjectWarehouseDO> list = projectWarehouseMapper.selectListByProjectId(projectId);
        return CollUtil.isNotEmpty(list) ? list.get(0).getWarehouseId() : null;
    }

    static PricingResolveResult resolvePricingItemByKeyword(ErpAiMemoryService memoryService,
                                                            ErpPricingItemService pricingItemService,
                                                            Long projectId, Long contractId,
                                                            String rawKeyword, int lineNo) {
        String kw = rawKeyword.trim();
        List<MemoryMarkdownEngine.MemoryTableRow> memoryMatches = findSection3Matches(memoryService, projectId, kw);
        List<PricingItemSimpleRespVO> dbItems = pricingItemService != null
                ? pricingItemService.getPricingItemSimpleList(projectId, contractId, null, null, kw)
                : Collections.emptyList();

        Map<Long, Map<String, Object>> mergedById = new LinkedHashMap<>();
        Set<Long> exactMatchIds = new LinkedHashSet<>();

        for (MemoryMarkdownEngine.MemoryTableRow row : memoryMatches) {
            Long tid = McpToolSupport.toLong(row.getTargetId());
            PricingItemSimpleRespVO matchedDb = null;
            if (tid != null && CollUtil.isNotEmpty(dbItems)) {
                matchedDb = dbItems.stream().filter(it -> Objects.equals(it.getId(), tid)).findFirst().orElse(null);
            }
            if (matchedDb == null && StrUtil.isNotBlank(row.getStandardName()) && CollUtil.isNotEmpty(dbItems)) {
                matchedDb = dbItems.stream()
                        .filter(it -> StrUtil.equalsIgnoreCase(it.getName(), row.getStandardName().trim()))
                        .findFirst().orElse(null);
            }

            Long resolvedId = matchedDb != null ? matchedDb.getId() : tid;
            if (resolvedId == null) {
                continue;
            }
            if (!mergedById.containsKey(resolvedId)) {
                Map<String, Object> candidate = matchedDb != null
                        ? buildPricingCandidateMap(matchedDb)
                        : buildMemoryOnlyPricingCandidate(resolvedId, row);
                candidate.put("fromMemory", true);
                candidate.put("memoryAlias", row.getKey());
                candidate.put("memoryNote", StrUtil.nullToEmpty(row.getRemark()));
                mergedById.put(resolvedId, candidate);
            }
            if (StrUtil.equalsIgnoreCase(StrUtil.trim(row.getKey()), kw)) {
                exactMatchIds.add(resolvedId);
            }
        }

        if (CollUtil.isNotEmpty(dbItems)) {
            for (PricingItemSimpleRespVO item : dbItems) {
                if (item.getId() == null) {
                    continue;
                }
                if (!mergedById.containsKey(item.getId())) {
                    mergedById.put(item.getId(), buildPricingCandidateMap(item));
                }
                if (StrUtil.equalsIgnoreCase(StrUtil.trim(item.getName()), kw)
                        || StrUtil.equalsIgnoreCase(StrUtil.trim(item.getCode()), kw)) {
                    exactMatchIds.add(item.getId());
                }
            }
        }

        List<Map<String, Object>> candidates = new ArrayList<>(mergedById.values());
        if (candidates.isEmpty()) {
            return PricingResolveResult.error(McpToolResult.validationError(
                    "第 " + lineNo + " 行未找到匹配的计价清单项（关键字：" + kw + "），请先核实计价清单"));
        }
        if (candidates.size() == 1) {
            return PricingResolveResult.ok(McpToolSupport.toLong(candidates.get(0).get("id")));
        }
        if (exactMatchIds.size() == 1) {
            return PricingResolveResult.ok(exactMatchIds.iterator().next());
        }
        return PricingResolveResult.error(McpToolResult.ambiguous(
                "第 " + lineNo + " 行计价清单关键字「" + kw + "」匹配到 " + candidates.size() + " 条候选项，请确认具体计价清单项（本次未落库）",
                candidates));
    }

    private static List<MemoryMarkdownEngine.MemoryTableRow> findSection3Matches(
            ErpAiMemoryService memoryService, Long projectId, String kw) {
        if (memoryService == null || StrUtil.isBlank(kw)) {
            return Collections.emptyList();
        }
        List<AiMemoryContentRespVO> docs = new ArrayList<>(2);
        if (projectId != null) {
            docs.add(safeGetMemory(memoryService, "project-" + projectId));
        }
        docs.add(safeGetMemory(memoryService, MemoryMarkdownEngine.SCOPE_GLOBAL));

        List<MemoryMarkdownEngine.MemoryTableRow> matched = new ArrayList<>();
        String lowerKw = kw.toLowerCase(Locale.ROOT);
        for (AiMemoryContentRespVO doc : docs) {
            if (doc == null || CollUtil.isEmpty(doc.getSection3Rows())) {
                continue;
            }
            for (MemoryMarkdownEngine.MemoryTableRow row : doc.getSection3Rows()) {
                if (StrUtil.isNotBlank(row.getType()) && !"PRICING_ITEM".equalsIgnoreCase(row.getType().trim())) {
                    continue;
                }
                String rowKey = StrUtil.nullToEmpty(row.getKey()).toLowerCase(Locale.ROOT);
                String stdName = StrUtil.nullToEmpty(row.getStandardName()).toLowerCase(Locale.ROOT);
                if ((!rowKey.isEmpty() && (rowKey.contains(lowerKw) || lowerKw.contains(rowKey)))
                        || (!stdName.isEmpty() && stdName.contains(lowerKw))) {
                    matched.add(row);
                }
            }
        }
        return matched;
    }

    private static AiMemoryContentRespVO safeGetMemory(ErpAiMemoryService memoryService, String scope) {
        try {
            return memoryService.getContent(scope);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Map<String, Object> buildPricingCandidateMap(PricingItemSimpleRespVO item) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", item.getId());
        map.put("code", StrUtil.nullToEmpty(item.getCode()));
        map.put("name", StrUtil.nullToEmpty(item.getName()));
        map.put("unit", StrUtil.nullToEmpty(item.getUnit()));
        map.put("unitPrice", item.getUnitPrice());
        map.put("scopeType", StrUtil.nullToEmpty(item.getScopeType()));
        map.put("description", StrUtil.nullToEmpty(item.getDescription()));
        return map;
    }

    private static Map<String, Object> buildMemoryOnlyPricingCandidate(Long id, MemoryMarkdownEngine.MemoryTableRow row) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("code", "");
        map.put("name", StrUtil.nullToEmpty(row.getStandardName()));
        map.put("unit", "");
        return map;
    }

    private static void saveAttachments(ErpFinAttachmentMapper finAttachmentMapper,
                                        String bizType, Long bizId,
                                        List<McpMediaIngestService.IngestedMedia> ingestedImages) {
        if (finAttachmentMapper == null || CollUtil.isEmpty(ingestedImages)) {
            return;
        }
        for (McpMediaIngestService.IngestedMedia media : ingestedImages) {
            ErpFinAttachmentDO att = ErpFinAttachmentDO.builder()
                    .bizType(bizType)
                    .bizId(bizId)
                    .fileId(media.getFileId())
                    .fileUrl(media.getFileUrl())
                    .fileName(media.getFileName())
                    .fileSize(media.getFileSize())
                    .build();
            finAttachmentMapper.insert(att);
        }
    }

    record PricingResolveResult(Long pricingItemId, McpToolResult errorResult) {
        static PricingResolveResult ok(Long pricingItemId) {
            return new PricingResolveResult(pricingItemId, null);
        }

        static PricingResolveResult error(McpToolResult errorResult) {
            return new PricingResolveResult(null, errorResult);
        }
    }

}
