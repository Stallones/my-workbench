package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.pricing.PricingItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.team.TeamSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MachineStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse.ErpWarehousePageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpWarehouseDO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Group A：项目记忆与主数据内部执行器
 */
@Component
@RequiredArgsConstructor
public class MemoryAndMasterTool {

    private static final Map<String, String> SEARCH_PERMISSION_MAP = Map.of(
            "PROJECT", "erp:project:query",
            "WORKER", "erp:worker:query",
            "TEAM", "erp:team:query",
            "WORK_TYPE", "erp:work-type:query",
            "SUPPLIER", "erp:supplier:query",
            "CATALOG", "erp:purchase-catalog:query",
            "PRICING_ITEM", "erp:pricing:query",
            "WAREHOUSE", "erp:warehouse:query",
            "MACHINE", "erp:machine:query"
    );

    private static final Map<String, String> MASTER_CREATE_PERMISSION_MAP = Map.of(
            "WORKER", "erp:worker:create",
            "TEAM", "erp:team:create",
            "SUPPLIER", "erp:supplier:create",
            "CATALOG", "erp:purchase-catalog:create",
            "MACHINE", "erp:machine:create"
    );

    private static final Map<String, String> MASTER_UPDATE_PERMISSION_MAP = Map.of(
            "WORKER", "erp:worker:update",
            "TEAM", "erp:team:update",
            "SUPPLIER", "erp:supplier:update",
            "CATALOG", "erp:purchase-catalog:update",
            "MACHINE", "erp:machine:update"
    );

    private final ErpAiMemoryService memoryService;
    private final SecurityFrameworkService securityFrameworkService;
    private final McpIdempotencyService idempotencyService;
    private final ErpProjectService projectService;
    private final ErpWorkerService workerService;
    private final ErpTeamService teamService;
    private final ErpWorkTypeService workTypeService;
    private final ErpSupplierService supplierService;
    private final ErpPurchaseCatalogService purchaseCatalogService;
    private final ErpPricingItemService pricingItemService;
    private final ErpWarehouseService warehouseService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpMachineService machineService;

    public McpToolResult erpMemoryRead(String scope) {
        String normalized = normalizeMemoryScope(scope, true);
        if (normalized == null) {
            return McpToolResult.validationError("记忆作用域格式不合法，应为 global、project-{id} 或纯数字项目ID：" + scope);
        }

        AiMemoryContentRespVO globalDoc = memoryService.getContent(MemoryMarkdownEngine.SCOPE_GLOBAL);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("global", globalDoc);

        if (MemoryMarkdownEngine.SCOPE_GLOBAL.equals(normalized)) {
            return McpToolResult.ok("已读取全局记忆（共 " + countItems(globalDoc) + " 条）", data);
        }

        Long projectId = Long.valueOf(normalized.substring("project-".length()));
        McpAuditContext.setProjectId(projectId);
        AiMemoryContentRespVO projectDoc = memoryService.getContent(normalized);
        data.put("project", projectDoc);
        return McpToolResult.ok(
                "已读取全局记忆（" + countItems(globalDoc) + " 条）与项目 " + projectId + " 记忆（" + countItems(projectDoc) + " 条）",
                data);
    }

    public McpToolResult erpMemoryUpsert(
            String scope,
            Integer section,
            String key,
            String type,
            String targetId,
            String standardName,
            String note) {
        String normalized = normalizeMemoryScope(scope, false);
        if (normalized == null) {
            return McpToolResult.validationError("记忆作用域格式不合法，应为 global 或 project-{id}：" + scope);
        }
        if (section == null || section < 1 || section > 4) {
            return McpToolResult.validationError("记忆章节号不合法，仅支持 1~4：" + section);
        }
        if (StrUtil.isBlank(key)) {
            return McpToolResult.validationError("记忆键名 key 不能为空");
        }
        if (normalized.startsWith("project-")) {
            Long projectId = Long.valueOf(normalized.substring("project-".length()));
            McpAuditContext.setProjectId(projectId);
        }

        Map<String, String> fields = new LinkedHashMap<>();
        if (section <= 3) {
            if (StrUtil.isNotBlank(type)) {
                fields.put("type", type.trim().toUpperCase(Locale.ROOT));
            }
            if (StrUtil.isNotBlank(targetId)) {
                fields.put("targetId", targetId.trim());
            }
            if (StrUtil.isNotBlank(standardName)) {
                fields.put("standardName", standardName.trim());
            }
            if (StrUtil.isNotBlank(note)) {
                fields.put("remark", note.trim());
            }
        } else {
            if (StrUtil.isNotBlank(type)) {
                fields.put("category", type.trim());
            }
            String ruleText = StrUtil.isNotBlank(note) ? note.trim()
                    : (StrUtil.isNotBlank(standardName) ? standardName.trim() : key.trim());
            fields.put("rule", ruleText);
        }

        AiMemoryContentRespVO updated = memoryService.upsertEntry(normalized, section, key.trim(), fields);
        return McpToolResult.ok(
                "已原子更新记忆 [" + normalized + "] 第 " + section + " 节：" + key.trim(),
                new McpToolResult.BizRef("MEMORY", null, normalized),
                updated);
    }

    public McpToolResult erpSearchEntities(
            String entityType,
            String keyword,
            Long projectId) {
        Map<String, Object> filters = keyword != null ? Map.of("keyword", keyword) : Collections.emptyMap();
        return erpSearchEntities(entityType, filters, projectId, null, null);
    }

    public McpToolResult erpSearchEntities(
            String entityType,
            Map<String, Object> filters,
            Long projectId,
            Integer pageNo,
            Integer pageSize) {
        if (StrUtil.isBlank(entityType)) {
            return McpToolResult.validationError("实体类型 entityType 不能为空");
        }
        String normalizedType = entityType.trim().toUpperCase(Locale.ROOT);
        String requiredPerm = SEARCH_PERMISSION_MAP.get(normalizedType);
        if (requiredPerm == null) {
            return McpToolResult.validationError("不支持的实体类型：" + entityType);
        }
        McpToolSupport.requirePermission(securityFrameworkService, requiredPerm);
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }

        Map<String, Object> f = filters != null ? filters : Collections.emptyMap();
        String kw = StrUtil.trimToEmpty(McpToolSupport.toStr(f.get("keyword")));
        String modeParam = StrUtil.trimToNull(McpToolSupport.toStr(f.get("mode")));
        boolean listMode = "LIST".equalsIgnoreCase(modeParam)
                || (StrUtil.isBlank(kw) && !"SEARCH".equalsIgnoreCase(modeParam));
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        DbQueryResult dbResult = queryDbCandidates(normalizedType, kw, f, projectId, page, size);
        List<Map<String, Object>> dbCandidates = dbResult.items();

        if (listMode) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entityType", normalizedType);
            data.put("mode", "LIST");
            data.put("items", dbCandidates);
            data.put("total", dbResult.total());
            data.put("pageNo", page);
            data.put("pageSize", size);
            return McpToolResult.ok(
                    String.format("已分页查询 %s 共 %d 条（第 %d 页，本页返回 %d 条）",
                            normalizedType, dbResult.total(), page, dbCandidates.size()),
                    data);
        }

        List<MemoryMarkdownEngine.MemoryTableRow> memoryMatches = findMemoryAliasMatches(normalizedType, kw, projectId);
        Map<Long, Map<String, Object>> mergedById = new LinkedHashMap<>();
        Set<String> exactMatchKeys = new LinkedHashSet<>();

        for (MemoryMarkdownEngine.MemoryTableRow row : memoryMatches) {
            Long tid = McpToolSupport.toLong(row.getTargetId());
            Map<String, Object> matched = null;
            if (tid != null) {
                matched = dbCandidates.stream()
                        .filter(c -> Objects.equals(McpToolSupport.toLong(c.get("id")), tid))
                        .findFirst()
                        .orElse(null);
            }
            if (matched == null && StrUtil.isNotBlank(row.getStandardName())) {
                matched = dbCandidates.stream()
                        .filter(c -> StrUtil.equalsIgnoreCase(McpToolSupport.toStr(c.get("name")), row.getStandardName()))
                        .findFirst()
                        .orElse(null);
            }
            if (matched != null) {
                Map<String, Object> copy = new LinkedHashMap<>(matched);
                copy.put("fromMemory", true);
                copy.put("memoryAlias", row.getKey());
                copy.put("memoryNote", row.getRemark());
                Long id = McpToolSupport.toLong(copy.get("id"));
                if (id != null) {
                    mergedById.put(id, copy);
                }
                if (StrUtil.isNotBlank(kw) && StrUtil.equalsIgnoreCase(row.getKey(), kw)) {
                    exactMatchKeys.add(String.valueOf(id));
                }
            } else if (tid != null) {
                Map<String, Object> memOnly = new LinkedHashMap<>();
                memOnly.put("id", tid);
                memOnly.put("name", row.getStandardName());
                memOnly.put("entityType", normalizedType);
                memOnly.put("fromMemory", true);
                memOnly.put("memoryAlias", row.getKey());
                memOnly.put("memoryNote", row.getRemark());
                mergedById.put(tid, memOnly);
                if (StrUtil.isNotBlank(kw) && StrUtil.equalsIgnoreCase(row.getKey(), kw)) {
                    exactMatchKeys.add(String.valueOf(tid));
                }
            }
        }

        for (Map<String, Object> item : dbCandidates) {
            Long id = McpToolSupport.toLong(item.get("id"));
            if (id != null && !mergedById.containsKey(id)) {
                mergedById.put(id, item);
            }
            if (StrUtil.isNotBlank(kw) && (StrUtil.equalsIgnoreCase(McpToolSupport.toStr(item.get("name")), kw)
                    || StrUtil.equalsIgnoreCase(McpToolSupport.toStr(item.get("code")), kw))) {
                exactMatchKeys.add(String.valueOf(id));
            }
        }

        List<Map<String, Object>> candidates = new ArrayList<>(mergedById.values());
        long effectiveTotal = Math.max(dbResult.total(), candidates.size());
        if (candidates.isEmpty()) {
            Map<String, Object> emptyData = new LinkedHashMap<>();
            emptyData.put("entityType", normalizedType);
            emptyData.put("mode", "SEARCH");
            emptyData.put("matchedCount", 0);
            emptyData.put("exactMatch", false);
            emptyData.put("items", candidates);
            emptyData.put("total", 0L);
            emptyData.put("pageNo", page);
            emptyData.put("pageSize", size);
            return McpToolResult.ok("未找到匹配的 " + normalizedType + "（关键字：" + kw + "）", emptyData);
        }
        if (candidates.size() == 1 || exactMatchKeys.size() == 1) {
            Map<String, Object> chosen = candidates.size() == 1 ? candidates.get(0)
                    : candidates.stream()
                    .filter(c -> exactMatchKeys.contains(String.valueOf(c.get("id"))))
                    .findFirst().orElse(candidates.get(0));
            List<Map<String, Object>> orderedItems = new ArrayList<>(candidates.size());
            orderedItems.add(chosen);
            for (Map<String, Object> c : candidates) {
                if (c != chosen) {
                    orderedItems.add(c);
                }
            }
            Map<String, Object> okData = new LinkedHashMap<>();
            okData.put("entityType", normalizedType);
            okData.put("mode", "SEARCH");
            okData.put("matchedCount", effectiveTotal);
            okData.put("exactMatch", exactMatchKeys.size() == 1);
            okData.put("items", orderedItems);
            okData.put("total", effectiveTotal);
            okData.put("pageNo", page);
            okData.put("pageSize", size);
            return McpToolResult.ok("已匹配到 " + normalizedType + "：" + chosen.get("name"), okData);
        }
        Map<String, Object> ambiguousData = new LinkedHashMap<>();
        ambiguousData.put("entityType", normalizedType);
        ambiguousData.put("mode", "SEARCH");
        ambiguousData.put("total", effectiveTotal);
        ambiguousData.put("pageNo", page);
        ambiguousData.put("pageSize", size);
        return McpToolResult.builder()
                .status(McpToolResult.STATUS_AMBIGUOUS)
                .summary("检索到 " + candidates.size() + " 个匹配的 " + normalizedType + "，请确认具体对象")
                .candidates(candidates)
                .data(ambiguousData)
                .build();
    }

    public McpToolResult erpUpsertMasterData(
            String entityType,
            String name,
            String code,
            String extraJson,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_upsert_master_data", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (StrUtil.isBlank(entityType)) {
            return McpToolResult.validationError("主数据类型 entityType 不能为空");
        }
        String normalizedType = entityType.trim().toUpperCase(Locale.ROOT);
        if (!MASTER_CREATE_PERMISSION_MAP.containsKey(normalizedType)) {
            return McpToolResult.validationError("仅支持维护非财务主数据 WORKER/TEAM/SUPPLIER/CATALOG/MACHINE，当前传入：" + entityType);
        }

        Map<String, Object> extra = parseExtraJson(extraJson);
        Long existingId = McpToolSupport.toLong(extra.get("id"));
        boolean isUpdate = existingId != null;
        String perm = isUpdate ? MASTER_UPDATE_PERMISSION_MAP.get(normalizedType)
                : MASTER_CREATE_PERMISSION_MAP.get(normalizedType);
        McpToolSupport.requirePermission(securityFrameworkService, perm);

        if (StrUtil.isBlank(name)) {
            return McpToolResult.validationError("主数据名称 name 不能为空");
        }
        String trimmedName = name.trim();

        Long resultId;
        String resultNo = StrUtil.trimToEmpty(code);
        Map<String, Object> detail;
        switch (normalizedType) {
            case "WORKER" -> {
                WorkerSaveReqVO reqVO = new WorkerSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setIdCard(isUpdate ? null : McpToolSupport.toStr(extra.get("idCard")));
                reqVO.setMobile(McpToolSupport.toStr(extra.get("mobile")));
                reqVO.setWorkTypeId(isUpdate ? null : McpToolSupport.toLong(extra.get("workTypeId")));
                reqVO.setEntryDate(McpToolSupport.parseDate(McpToolSupport.toStr(extra.get("entryDate")), null));
                reqVO.setLeaveDate(McpToolSupport.parseDate(McpToolSupport.toStr(extra.get("leaveDate")), null));
                reqVO.setStatus(isUpdate ? null : WorkerStatusEnum.DISABLED.getStatus());
                reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                if (!isUpdate && StrUtil.isBlank(reqVO.getIdCard())) {
                    return McpToolResult.validationError("新增工人档案必须提供身份证号 idCard");
                }
                if (isUpdate) {
                    workerService.updateWorker(reqVO);
                    resultId = existingId;
                } else {
                    resultId = workerService.createWorker(reqVO);
                }
                WorkerRespVO vo = workerService.getWorkerVO(resultId);
                resultNo = vo != null ? vo.getNo() : resultNo;
                detail = buildMasterDataSummary(
                        resultId,
                        vo != null ? StrUtil.blankToDefault(vo.getName(), trimmedName) : trimmedName,
                        "no",
                        vo != null ? vo.getNo() : null,
                        vo != null ? vo.getStatus() : null,
                        null);
            }
            case "TEAM" -> {
                TeamSaveReqVO reqVO = new TeamSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setProjectId(McpToolSupport.toLong(extra.get("projectId")));
                reqVO.setWorkTypeId(isUpdate ? null : McpToolSupport.toLong(extra.get("workTypeId")));
                reqVO.setLeaderWorkerId(McpToolSupport.toLong(extra.get("leaderWorkerId")));
                reqVO.setStatus(isUpdate ? null : WorkerStatusEnum.DISABLED.getStatus());
                reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                if (reqVO.getProjectId() != null) {
                    McpAuditContext.setProjectId(reqVO.getProjectId());
                }
                if (isUpdate) {
                    teamService.updateTeam(reqVO);
                    resultId = existingId;
                } else {
                    resultId = teamService.createTeam(reqVO);
                }
                TeamRespVO vo = teamService.getTeamVO(resultId);
                resultNo = vo != null ? vo.getNo() : resultNo;
                detail = buildMasterDataSummary(
                        resultId,
                        vo != null ? StrUtil.blankToDefault(vo.getName(), trimmedName) : trimmedName,
                        "no",
                        vo != null ? vo.getNo() : null,
                        vo != null ? vo.getStatus() : null,
                        null);
            }
            case "SUPPLIER" -> {
                ErpSupplierSaveReqVO reqVO = new ErpSupplierSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setSupplierType(McpToolSupport.toStr(extra.get("supplierType")));
                reqVO.setContact(McpToolSupport.toStr(extra.get("contact")));
                reqVO.setMobile(McpToolSupport.toStr(extra.get("mobile")));
                reqVO.setTelephone(McpToolSupport.toStr(extra.get("telephone")));
                reqVO.setEmail(McpToolSupport.toStr(extra.get("email")));
                ErpSupplierDO existingSupplier = isUpdate ? supplierService.getSupplier(existingId) : null;
                if (isUpdate) {
                    reqVO.setStatus(existingSupplier != null && existingSupplier.getStatus() != null
                            ? existingSupplier.getStatus()
                            : CommonStatusEnum.DISABLE.getStatus());
                    reqVO.setSort(existingSupplier != null && existingSupplier.getSort() != null
                            ? existingSupplier.getSort() : 0);
                } else {
                    reqVO.setStatus(CommonStatusEnum.DISABLE.getStatus());
                    reqVO.setSort(0);
                }
                reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                if (isUpdate) {
                    supplierService.updateSupplier(reqVO);
                    resultId = existingId;
                } else {
                    resultId = supplierService.createSupplier(reqVO);
                }
                ErpSupplierDO supplier = supplierService.getSupplier(resultId);
                detail = buildMasterDataSummary(
                        resultId,
                        supplier != null ? StrUtil.blankToDefault(supplier.getName(), trimmedName) : trimmedName,
                        null,
                        null,
                        supplier != null ? supplier.getStatus() : null,
                        null);
            }
            case "CATALOG" -> {
                ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO();
                ErpPurchaseCatalogDO existingCatalog = isUpdate
                        ? purchaseCatalogService.getPurchaseCatalog(existingId) : null;
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setCategory(extra.containsKey("category")
                        ? McpToolSupport.toStr(extra.get("category"))
                        : (existingCatalog != null ? existingCatalog.getCategory() : null));
                reqVO.setSpec(extra.containsKey("spec")
                        ? McpToolSupport.toStr(extra.get("spec"))
                        : (existingCatalog != null ? existingCatalog.getSpec() : null));
                reqVO.setUnit(isUpdate
                        ? (existingCatalog != null ? existingCatalog.getUnit() : null)
                        : McpToolSupport.toStr(extra.get("unit")));
                reqVO.setSupplierId(isUpdate
                        ? (existingCatalog != null ? existingCatalog.getSupplierId() : null)
                        : McpToolSupport.toLong(extra.get("supplierId")));
                reqVO.setStatus(isUpdate ? null : CommonStatusEnum.DISABLE.getStatus());
                reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                if (reqVO.getSupplierId() == null || StrUtil.isBlank(reqVO.getUnit())) {
                    return McpToolResult.validationError("采购物料目录必须提供 supplierId 和 unit");
                }
                if (isUpdate) {
                    purchaseCatalogService.updatePurchaseCatalog(reqVO);
                    resultId = existingId;
                } else {
                    resultId = purchaseCatalogService.createPurchaseCatalog(reqVO);
                }
                ErpPurchaseCatalogDO catalog = purchaseCatalogService.getPurchaseCatalog(resultId);
                resultNo = catalog != null ? catalog.getCode() : resultNo;
                detail = buildMasterDataSummary(
                        resultId,
                        catalog != null ? StrUtil.blankToDefault(catalog.getName(), trimmedName) : trimmedName,
                        "code",
                        catalog != null ? catalog.getCode() : null,
                        catalog != null ? catalog.getStatus() : null,
                        null);
            }
            case "MACHINE" -> {
                MachineSaveReqVO reqVO = new MachineSaveReqVO();
                MachineRespVO existingMachine = null;
                if (isUpdate) {
                    existingMachine = machineService.getMachine(existingId);
                    if (existingMachine == null) {
                        return McpToolResult.validationError("机械档案不存在：" + existingId);
                    }
                }
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setModel(extra.containsKey("model")
                        ? McpToolSupport.toStr(extra.get("model"))
                        : (existingMachine != null ? existingMachine.getModel() : null));
                reqVO.setPlateOrSerial(extra.containsKey("plateOrSerial")
                        ? McpToolSupport.toStr(extra.get("plateOrSerial"))
                        : (existingMachine != null ? existingMachine.getPlateOrSerial() : null));
                if (isUpdate) {
                    reqVO.setOwnershipType(existingMachine.getOwnershipType());
                    reqVO.setSupplierId(existingMachine.getSupplierId());
                    reqVO.setBillingUnit(StrUtil.blankToDefault(existingMachine.getBillingUnit(), "DAY"));
                    reqVO.setStatus(null);
                } else {
                    reqVO.setOwnershipType(StrUtil.blankToDefault(
                            McpToolSupport.toStr(extra.get("ownershipType")), "LEASED"));
                    reqVO.setSupplierId(McpToolSupport.toLong(extra.get("supplierId")));
                    reqVO.setBillingUnit("DAY");
                    reqVO.setStatus(MachineStatusEnum.DISABLE.getStatus());
                }
                reqVO.setRemark(extra.containsKey("remark")
                        ? McpToolSupport.toStr(extra.get("remark"))
                        : (existingMachine != null ? existingMachine.getRemark() : null));
                if (isUpdate) {
                    machineService.updateMachine(reqVO);
                    resultId = existingId;
                } else {
                    resultId = machineService.createMachine(reqVO);
                }
                MachineRespVO vo = machineService.getMachine(resultId);
                resultNo = vo != null ? vo.getNo() : resultNo;
                String ownershipType = vo != null
                        ? StrUtil.blankToDefault(vo.getOwnershipType(), reqVO.getOwnershipType())
                        : reqVO.getOwnershipType();
                detail = buildMasterDataSummary(
                        resultId,
                        vo != null ? StrUtil.blankToDefault(vo.getName(), trimmedName) : trimmedName,
                        "no",
                        vo != null ? vo.getNo() : null,
                        vo != null ? vo.getStatus() : null,
                        ownershipType);
            }
            default -> {
                return McpToolResult.validationError("不支持的主数据类型：" + entityType);
            }
        }

        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(normalizedType, resultId, resultNo);
        McpAuditContext.setBizRef(normalizedType, resultId, resultNo);
        McpToolResult result = McpToolResult.ok(
                (isUpdate ? "已更新" : "已创建") + " " + normalizedType + "：" + trimmedName,
                bizRef,
                detail);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_upsert_master_data", idempotencyKey, result);
    }

    private static Map<String, Object> buildMasterDataSummary(Long id, String name, String codeField,
                                                             String codeValue, Integer status,
                                                             String ownershipType) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", id);
        if (StrUtil.isNotBlank(name)) {
            summary.put("name", name);
        }
        if (StrUtil.isNotBlank(codeField) && StrUtil.isNotBlank(codeValue)) {
            summary.put(codeField, codeValue);
        }
        if (status != null) {
            summary.put("status", status);
        }
        if (StrUtil.isNotBlank(ownershipType)) {
            summary.put("ownershipType", ownershipType);
        }
        return summary;
    }

    private List<MemoryMarkdownEngine.MemoryTableRow> findMemoryAliasMatches(String entityType, String kw, Long projectId) {
        if (StrUtil.isBlank(kw) || !McpToolSupport.hasPermission(securityFrameworkService, "erp:ai-memory:query")) {
            return Collections.emptyList();
        }
        List<AiMemoryContentRespVO> docs = new ArrayList<>();
        if (projectId != null) {
            docs.add(safeGetMemory("project-" + projectId));
        }
        docs.add(safeGetMemory(MemoryMarkdownEngine.SCOPE_GLOBAL));

        List<MemoryMarkdownEngine.MemoryTableRow> matched = new ArrayList<>();
        String lowerKw = kw.toLowerCase(Locale.ROOT);
        for (AiMemoryContentRespVO doc : docs) {
            if (doc == null) {
                continue;
            }
            List<MemoryMarkdownEngine.MemoryTableRow> rows = switch (entityType) {
                case "WORKER", "TEAM" -> doc.getSection1Rows();
                case "SUPPLIER", "CATALOG" -> doc.getSection2Rows();
                case "PRICING_ITEM" -> doc.getSection3Rows();
                default -> Collections.emptyList();
            };
            if (CollUtil.isEmpty(rows)) {
                continue;
            }
            for (MemoryMarkdownEngine.MemoryTableRow row : rows) {
                if (StrUtil.isNotBlank(row.getType()) && !entityType.equalsIgnoreCase(row.getType().trim())) {
                    continue;
                }
                String rowKey = StrUtil.nullToEmpty(row.getKey()).toLowerCase(Locale.ROOT);
                String stdName = StrUtil.nullToEmpty(row.getStandardName()).toLowerCase(Locale.ROOT);
                if (rowKey.contains(lowerKw) || lowerKw.contains(rowKey) || stdName.contains(lowerKw)) {
                    matched.add(row);
                }
            }
        }
        return matched;
    }

    private AiMemoryContentRespVO safeGetMemory(String scope) {
        try {
            return memoryService.getContent(scope);
        } catch (Exception ignored) {
            return null;
        }
    }

    private record DbQueryResult(List<Map<String, Object>> items, long total) {
    }

    private DbQueryResult queryDbCandidates(String entityType,
                                            String kw,
                                            Map<String, Object> filters,
                                            Long projectId,
                                            int pageNo,
                                            int pageSize) {
        List<Map<String, Object>> list = new ArrayList<>();
        long total = 0L;
        Integer statusFilter = McpToolSupport.toInteger(filters.get("status"));
        switch (entityType) {
            case "PROJECT" -> {
                ProjectPageReqVO req = new ProjectPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<ProjectRespVO> page = projectService.getProjectPage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (ProjectRespVO p : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("status", p.getStatus());
                            extra.put("location", StrUtil.nullToEmpty(p.getLocation()));
                            list.add(candidateMap("PROJECT", p.getId(), p.getNo(), p.getName(), extra));
                        }
                    }
                }
            }
            case "WORK_TYPE" -> {
                WorkTypePageReqVO req = new WorkTypePageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<WorkTypeRespVO> page = workTypeService.getWorkTypePage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (WorkTypeRespVO wt : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("status", wt.getStatus());
                            extra.put("defaultDailyWage", wt.getDefaultDailyWage());
                            extra.put("sort", wt.getSort());
                            extra.put("remark", StrUtil.nullToEmpty(wt.getRemark()));
                            list.add(candidateMap("WORK_TYPE", wt.getId(), wt.getCode(), wt.getName(), extra));
                        }
                    }
                }
            }
            case "WORKER" -> {
                WorkerPageReqVO req = new WorkerPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setWorkTypeId(McpToolSupport.toLong(filters.get("workTypeId")));
                req.setMobile(StrUtil.trimToNull(McpToolSupport.toStr(filters.get("mobile"))));
                req.setNo(StrUtil.trimToNull(McpToolSupport.toStr(filters.get("no"))));
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<WorkerRespVO> page = workerService.getWorkerPage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (WorkerRespVO w : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("workTypeId", w.getWorkTypeId());
                            extra.put("workTypeName", StrUtil.nullToEmpty(w.getWorkTypeName()));
                            extra.put("effectiveDailyWage", w.getEffectiveDailyWage());
                            extra.put("mobile", StrUtil.nullToEmpty(w.getMobile()));
                            extra.put("status", w.getStatus());
                            list.add(candidateMap("WORKER", w.getId(), w.getNo(), w.getName(), extra));
                        }
                    }
                }
            }
            case "TEAM" -> {
                TeamPageReqVO req = new TeamPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setProjectId(projectId);
                req.setStatus(statusFilter);
                req.setWorkTypeId(McpToolSupport.toLong(filters.get("workTypeId")));
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<TeamRespVO> page = teamService.getTeamPage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (TeamRespVO t : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("projectId", t.getProjectId() != null ? t.getProjectId() : 0L);
                            extra.put("workTypeId", t.getWorkTypeId());
                            extra.put("workTypeName", StrUtil.nullToEmpty(t.getWorkTypeName()));
                            extra.put("status", t.getStatus());
                            list.add(candidateMap("TEAM", t.getId(), t.getNo(), t.getName(), extra));
                        }
                    }
                }
            }
            case "SUPPLIER" -> {
                ErpSupplierPageReqVO req = new ErpSupplierPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setSupplierType(StrUtil.trimToNull(McpToolSupport.toStr(filters.get("supplierType"))));
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<ErpSupplierDO> page = supplierService.getSupplierPage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (ErpSupplierDO s : page.getList()) {
                            if (statusFilter != null && !Objects.equals(statusFilter, s.getStatus())) {
                                continue;
                            }
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("supplierType", StrUtil.nullToEmpty(s.getSupplierType()));
                            extra.put("contact", StrUtil.nullToEmpty(s.getContact()));
                            extra.put("mobile", StrUtil.nullToEmpty(s.getMobile()));
                            extra.put("status", s.getStatus());
                            list.add(candidateMap("SUPPLIER", s.getId(), "", s.getName(), extra));
                        }
                        if (statusFilter != null) {
                            total = list.size();
                        }
                    }
                }
            }
            case "CATALOG" -> {
                ErpPurchaseCatalogPageReqVO req = new ErpPurchaseCatalogPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setSupplierId(McpToolSupport.toLong(filters.get("supplierId")));
                req.setCategory(StrUtil.trimToNull(McpToolSupport.toStr(filters.get("category"))));
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<ErpPurchaseCatalogDO> page = purchaseCatalogService.getPurchaseCatalogPage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (ErpPurchaseCatalogDO c : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("spec", StrUtil.nullToEmpty(c.getSpec()));
                            extra.put("unit", StrUtil.nullToEmpty(c.getUnit()));
                            extra.put("category", StrUtil.nullToEmpty(c.getCategory()));
                            extra.put("supplierId", c.getSupplierId());
                            extra.put("refUnitPrice", c.getRefUnitPrice());
                            extra.put("status", c.getStatus());
                            list.add(candidateMap("CATALOG", c.getId(), c.getCode(), c.getName(), extra));
                        }
                    }
                }
            }
            case "PRICING_ITEM" -> {
                if (projectId != null) {
                    List<PricingItemSimpleRespVO> items = pricingItemService.getPricingItemSimpleList(
                            projectId, null, null, null, StrUtil.blankToDefault(kw, null));
                    if (CollUtil.isNotEmpty(items)) {
                        total = items.size();
                        int fromIdx = Math.min((pageNo - 1) * pageSize, items.size());
                        int toIdx = Math.min(fromIdx + pageSize, items.size());
                        for (PricingItemSimpleRespVO item : items.subList(fromIdx, toIdx)) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("unit", StrUtil.nullToEmpty(item.getUnit()));
                            extra.put("unitPrice", item.getUnitPrice());
                            extra.put("scopeType", StrUtil.nullToEmpty(item.getScopeType()));
                            list.add(candidateMap("PRICING_ITEM", item.getId(), item.getCode(), item.getName(), extra));
                        }
                    }
                } else {
                    PricingItemPageReqVO req = new PricingItemPageReqVO();
                    req.setKeyword(StrUtil.blankToDefault(kw, null));
                    req.setStatus(statusFilter);
                    req.setPageNo(pageNo);
                    req.setPageSize(pageSize);
                    PageResult<PricingItemRespVO> page = pricingItemService.getPricingItemPage(req);
                    if (page != null) {
                        total = page.getTotal() != null ? page.getTotal() : 0L;
                        if (CollUtil.isNotEmpty(page.getList())) {
                            for (PricingItemRespVO item : page.getList()) {
                                Map<String, Object> extra = new LinkedHashMap<>();
                                extra.put("projectId", item.getProjectId());
                                extra.put("unit", StrUtil.nullToEmpty(item.getUnit()));
                                extra.put("unitPrice", item.getUnitPrice());
                                list.add(candidateMap("PRICING_ITEM", item.getId(), item.getCode(), item.getName(), extra));
                            }
                        }
                    }
                }
            }
            case "WAREHOUSE" -> {
                Set<Long> projectWarehouseIds = null;
                if (projectId != null && projectWarehouseMapper != null) {
                    List<ErpProjectWarehouseDO> pwList = projectWarehouseMapper.selectListByProjectId(projectId);
                    if (CollUtil.isNotEmpty(pwList)) {
                        projectWarehouseIds = new HashSet<>();
                        for (ErpProjectWarehouseDO pw : pwList) {
                            projectWarehouseIds.add(pw.getWarehouseId());
                        }
                    }
                }
                ErpWarehousePageReqVO req = new ErpWarehousePageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<ErpWarehouseDO> page = warehouseService.getWarehousePage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (ErpWarehouseDO w : page.getList()) {
                            if (projectWarehouseIds != null && !projectWarehouseIds.contains(w.getId())) {
                                continue;
                            }
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("address", StrUtil.nullToEmpty(w.getAddress()));
                            extra.put("defaultStatus", Boolean.TRUE.equals(w.getDefaultStatus()));
                            extra.put("status", w.getStatus());
                            list.add(candidateMap("WAREHOUSE", w.getId(), "", w.getName(), extra));
                        }
                        if (projectWarehouseIds != null) {
                            total = list.size();
                        }
                    }
                }
            }
            case "MACHINE" -> {
                MachinePageReqVO req = new MachinePageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(statusFilter);
                req.setOwnershipType(StrUtil.trimToNull(McpToolSupport.toStr(filters.get("ownershipType"))));
                req.setSupplierId(McpToolSupport.toLong(filters.get("supplierId")));
                req.setPageNo(pageNo);
                req.setPageSize(pageSize);
                PageResult<MachineRespVO> page = machineService.getMachinePage(req);
                if (page != null) {
                    total = page.getTotal() != null ? page.getTotal() : 0L;
                    if (CollUtil.isNotEmpty(page.getList())) {
                        for (MachineRespVO m : page.getList()) {
                            Map<String, Object> extra = new LinkedHashMap<>();
                            extra.put("model", StrUtil.nullToEmpty(m.getModel()));
                            extra.put("ownershipType", StrUtil.nullToEmpty(m.getOwnershipType()));
                            extra.put("defaultDailyRate", m.getDefaultDailyRate());
                            extra.put("status", m.getStatus());
                            list.add(candidateMap("MACHINE", m.getId(), m.getNo(), m.getName(), extra));
                        }
                    }
                }
            }
            default -> {
            }
        }
        return new DbQueryResult(list, total);
    }

    private Map<String, Object> candidateMap(String entityType, Long id, String code, String name,
                                             Map<String, Object> extra) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("entityType", entityType);
        map.put("id", id);
        map.put("code", StrUtil.nullToEmpty(code));
        map.put("name", StrUtil.nullToEmpty(name));
        if (extra != null) {
            map.putAll(extra);
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseExtraJson(String extraJson) {
        if (StrUtil.isBlank(extraJson)) {
            return Collections.emptyMap();
        }
        Map<String, Object> parsed = JsonUtils.parseObject(extraJson, Map.class);
        return parsed != null ? parsed : Collections.emptyMap();
    }

    private String normalizeMemoryScope(String scope, boolean defaultGlobal) {
        if (StrUtil.isBlank(scope)) {
            return defaultGlobal ? MemoryMarkdownEngine.SCOPE_GLOBAL : null;
        }
        String trimmed = scope.trim();
        if (MemoryMarkdownEngine.SCOPE_GLOBAL.equalsIgnoreCase(trimmed)) {
            return MemoryMarkdownEngine.SCOPE_GLOBAL;
        }
        if (trimmed.matches("^[1-9]\\d*$")) {
            return "project-" + trimmed;
        }
        if (trimmed.matches("^project-[1-9]\\d*$")) {
            return trimmed;
        }
        return null;
    }

    private int countItems(AiMemoryContentRespVO doc) {
        if (doc == null) {
            return 0;
        }
        return (doc.getSection1Rows() != null ? doc.getSection1Rows().size() : 0)
                + (doc.getSection2Rows() != null ? doc.getSection2Rows().size() : 0)
                + (doc.getSection3Rows() != null ? doc.getSection3Rows().size() : 0)
                + (doc.getSection4Rules() != null ? doc.getSection4Rules().size() : 0);
    }

}
