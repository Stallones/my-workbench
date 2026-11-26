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
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachinePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.project.ProjectRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierQuickCreateReqVO;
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
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Group A：项目记忆与主数据 MCP 工具
 */
@Component
@RequiredArgsConstructor
public class MemoryAndMasterTool {

    private static final Map<String, String> SEARCH_PERMISSION_MAP = Map.of(
            "PROJECT", "erp:project:query",
            "WORKER", "erp:worker:query",
            "TEAM", "erp:team:query",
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
    private final ErpSupplierService supplierService;
    private final ErpPurchaseCatalogService purchaseCatalogService;
    private final ErpPricingItemService pricingItemService;
    private final ErpWarehouseService warehouseService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpMachineService machineService;

    @Tool(name = "erp_memory_read",
            description = "读取项目记忆与全局记忆（global.md 与 project-{id}.md）。在进行人员、物料、供应商或计价清单消歧前先调用本工具获取别名与业务习惯。")
    @McpAudit(toolName = "erp_memory_read", module = "MEMORY", actionType = "READ", bizType = "MEMORY")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:query')")
    public McpToolResult erpMemoryRead(
            @ToolParam(required = false, description = "记忆作用域：传 'global' 或留空只读全局记忆；传项目ID（如 '1024'）或 'project-1024' 时同时返回全局与该项目记忆")
            String scope) {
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

    @Tool(name = "erp_memory_upsert",
            description = "按章节和键名原子新增或更新一条项目记忆或全局记忆（禁止整篇覆盖）。仅允许在用户明确确认映射或规则后调用，禁止擅自写入猜测。")
    @McpAudit(toolName = "erp_memory_upsert", module = "MEMORY", actionType = "MEMORY", bizType = "MEMORY")
    @PreAuthorize("@ss.hasPermission('erp:ai-memory:update')")
    public McpToolResult erpMemoryUpsert(
            @ToolParam(description = "作用域：'global'、'project-{id}' 或项目ID") String scope,
            @ToolParam(description = "章节号（1=人员与班组映射，2=供应商与物料目录映射，3=计价清单映射，4=业务规则与习惯）") Integer section,
            @ToolParam(description = "口语别名/现场简称/规则键名，第4节可传 '[分类]' 或简述") String key,
            @ToolParam(required = false, description = "目标类型：WORKER/TEAM/SUPPLIER/CATALOG/PRICING_ITEM，第4节可传规则分类如 报销/采购") String type,
            @ToolParam(required = false, description = "目标实体ID（第1~3节填写）") String targetId,
            @ToolParam(required = false, description = "标准名称/规格/清单编码与名称（第1~3节填写）") String standardName,
            @ToolParam(required = false, description = "备注/换算/习惯口径，或第4节规则正文（提示：仅在用户明确确认后写入）") String note) {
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

    @Tool(name = "erp_search_entities",
            description = "统一模糊检索 ERP 主数据：PROJECT/WORKER/TEAM/SUPPLIER/CATALOG/PRICING_ITEM/WAREHOUSE/MACHINE；自动结合全局与项目记忆同义词匹配并返回候选。")
    @McpAudit(toolName = "erp_search_entities", module = "MASTER", actionType = "READ", bizType = "MASTER_SEARCH")
    public McpToolResult erpSearchEntities(
            @ToolParam(description = "实体类型：PROJECT / WORKER / TEAM / SUPPLIER / CATALOG / PRICING_ITEM / WAREHOUSE / MACHINE") String entityType,
            @ToolParam(required = false, description = "搜索关键字/口语别名/编码") String keyword,
            @ToolParam(required = false, description = "所属项目ID，用于限定范围与读取 project-{id} 记忆") Long projectId) {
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

        String kw = StrUtil.trimToEmpty(keyword);
        List<MemoryMarkdownEngine.MemoryTableRow> memoryMatches = findMemoryAliasMatches(normalizedType, kw, projectId);
        List<Map<String, Object>> dbCandidates = queryDbCandidates(normalizedType, kw, projectId);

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
        if (candidates.isEmpty()) {
            return McpToolResult.ok("未找到匹配的 " + normalizedType + "（关键字：" + kw + "）",
                    Map.of("entityType", normalizedType, "matchedCount", 0, "exactMatch", false, "candidates", candidates));
        }
        if (candidates.size() == 1 || exactMatchKeys.size() == 1) {
            Map<String, Object> chosen = candidates.size() == 1 ? candidates.get(0)
                    : candidates.stream()
                    .filter(c -> exactMatchKeys.contains(String.valueOf(c.get("id"))))
                    .findFirst().orElse(candidates.get(0));
            return McpToolResult.ok(
                    "已匹配到 " + normalizedType + "：" + chosen.get("name"),
                    Map.of("entityType", normalizedType, "matchedCount", candidates.size(),
                            "exactMatch", exactMatchKeys.size() == 1, "item", chosen, "candidates", candidates));
        }
        return McpToolResult.ambiguous(
                "检索到 " + candidates.size() + " 个匹配的 " + normalizedType + "，请确认具体对象",
                candidates);
    }

    @Tool(name = "erp_upsert_master_data",
            description = "新增或更新非财务主数据（仅支持 WORKER/TEAM/SUPPLIER/CATALOG/MACHINE），动态校验对应模块 create/update 权限，禁止操作财务主数据。")
    @McpAudit(toolName = "erp_upsert_master_data", module = "MASTER", actionType = "WRITE", bizType = "MASTER_DATA")
    public McpToolResult erpUpsertMasterData(
            @ToolParam(description = "主数据类型：WORKER / TEAM / SUPPLIER / CATALOG / MACHINE") String entityType,
            @ToolParam(description = "名称") String name,
            @ToolParam(required = false, description = "编码（可选；多数主数据由后端自动生成）") String code,
            @ToolParam(required = false, description = "扩展属性 JSON 字符串，如 {\"id\":100,\"mobile\":\"138...\",\"supplierId\":15,\"unit\":\"kg\"}") String extraJson,
            @ToolParam(required = false, description = "可选幂等键") String idempotencyKey) {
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
        Object detail;
        switch (normalizedType) {
            case "WORKER" -> {
                WorkerSaveReqVO reqVO = new WorkerSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setIdCard(McpToolSupport.toStr(extra.get("idCard")));
                reqVO.setMobile(McpToolSupport.toStr(extra.get("mobile")));
                reqVO.setWorkTypeId(McpToolSupport.toLong(extra.get("workTypeId")));
                reqVO.setDefaultDailyWage(McpToolSupport.toBigDecimal(extra.get("defaultDailyWage")));
                reqVO.setTaxType(McpToolSupport.toStr(extra.get("taxType")));
                reqVO.setEntryDate(McpToolSupport.parseDate(McpToolSupport.toStr(extra.get("entryDate")), null));
                reqVO.setStatus(McpToolSupport.toInteger(extra.get("status")));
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
                detail = vo != null ? vo : Map.of("id", resultId, "name", trimmedName);
            }
            case "TEAM" -> {
                TeamSaveReqVO reqVO = new TeamSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setProjectId(McpToolSupport.toLong(extra.get("projectId")));
                reqVO.setWorkTypeId(McpToolSupport.toLong(extra.get("workTypeId")));
                reqVO.setLeaderWorkerId(McpToolSupport.toLong(extra.get("leaderWorkerId")));
                reqVO.setStatus(McpToolSupport.toInteger(extra.get("status")));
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
                detail = vo != null ? vo : Map.of("id", resultId, "name", trimmedName);
            }
            case "SUPPLIER" -> {
                if (isUpdate) {
                    ErpSupplierSaveReqVO reqVO = new ErpSupplierSaveReqVO();
                    reqVO.setId(existingId);
                    reqVO.setName(trimmedName);
                    reqVO.setSupplierType(McpToolSupport.toStr(extra.get("supplierType")));
                    reqVO.setContact(McpToolSupport.toStr(extra.get("contact")));
                    reqVO.setMobile(McpToolSupport.toStr(extra.get("mobile")));
                    reqVO.setTelephone(McpToolSupport.toStr(extra.get("telephone")));
                    reqVO.setTaxNo(McpToolSupport.toStr(extra.get("taxNo")));
                    reqVO.setTaxPercent(McpToolSupport.toBigDecimal(extra.get("taxPercent")));
                    reqVO.setStatus(extra.get("status") != null ? McpToolSupport.toInteger(extra.get("status"))
                            : CommonStatusEnum.ENABLE.getStatus());
                    reqVO.setSort(extra.get("sort") != null ? McpToolSupport.toInteger(extra.get("sort")) : 0);
                    reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                    supplierService.updateSupplier(reqVO);
                    resultId = existingId;
                } else {
                    ErpSupplierQuickCreateReqVO reqVO = new ErpSupplierQuickCreateReqVO();
                    reqVO.setName(trimmedName);
                    reqVO.setSupplierType(McpToolSupport.toStr(extra.get("supplierType")));
                    reqVO.setContact(McpToolSupport.toStr(extra.get("contact")));
                    reqVO.setMobile(McpToolSupport.toStr(extra.get("mobile")));
                    reqVO.setTaxPercent(McpToolSupport.toBigDecimal(extra.get("taxPercent")));
                    resultId = supplierService.quickCreateSupplier(reqVO);
                }
                ErpSupplierDO supplier = supplierService.getSupplier(resultId);
                detail = supplier != null ? supplier : Map.of("id", resultId, "name", trimmedName);
            }
            case "CATALOG" -> {
                ErpPurchaseCatalogSaveReqVO reqVO = new ErpPurchaseCatalogSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setCategory(McpToolSupport.toStr(extra.get("category")));
                reqVO.setSpec(McpToolSupport.toStr(extra.get("spec")));
                reqVO.setUnit(McpToolSupport.toStr(extra.get("unit")));
                reqVO.setSupplierId(McpToolSupport.toLong(extra.get("supplierId")));
                reqVO.setRefUnitPrice(McpToolSupport.toBigDecimal(extra.get("refUnitPrice")));
                reqVO.setDefaultInvoiceType(McpToolSupport.toStr(extra.get("defaultInvoiceType")));
                reqVO.setDefaultTaxPercent(McpToolSupport.toBigDecimal(extra.get("defaultTaxPercent")));
                reqVO.setStatus(extra.get("status") != null ? McpToolSupport.toInteger(extra.get("status")) : 0);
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
                detail = catalog != null ? catalog : Map.of("id", resultId, "name", trimmedName);
            }
            case "MACHINE" -> {
                MachineSaveReqVO reqVO = new MachineSaveReqVO();
                reqVO.setId(existingId);
                reqVO.setName(trimmedName);
                reqVO.setModel(McpToolSupport.toStr(extra.get("model")));
                reqVO.setPlateOrSerial(McpToolSupport.toStr(extra.get("plateOrSerial")));
                reqVO.setOwnershipType(StrUtil.blankToDefault(McpToolSupport.toStr(extra.get("ownershipType")), "LEASED"));
                reqVO.setSupplierId(McpToolSupport.toLong(extra.get("supplierId")));
                reqVO.setBillingUnit(StrUtil.blankToDefault(McpToolSupport.toStr(extra.get("billingUnit")), "DAY"));
                reqVO.setDefaultDailyRate(McpToolSupport.toBigDecimal(extra.get("defaultDailyRate")));
                reqVO.setFuelIncluded(McpToolSupport.toBoolean(extra.get("fuelIncluded")));
                reqVO.setRepairIncluded(McpToolSupport.toBoolean(extra.get("repairIncluded")));
                reqVO.setStatus(McpToolSupport.toInteger(extra.get("status")));
                reqVO.setRemark(McpToolSupport.toStr(extra.get("remark")));
                if (isUpdate) {
                    machineService.updateMachine(reqVO);
                    resultId = existingId;
                } else {
                    resultId = machineService.createMachine(reqVO);
                }
                MachineRespVO vo = machineService.getMachine(resultId);
                resultNo = vo != null ? vo.getNo() : resultNo;
                detail = vo != null ? vo : Map.of("id", resultId, "name", trimmedName);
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

    private List<Map<String, Object>> queryDbCandidates(String entityType, String kw, Long projectId) {
        List<Map<String, Object>> list = new ArrayList<>();
        switch (entityType) {
            case "PROJECT" -> {
                ProjectPageReqVO req = new ProjectPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<ProjectRespVO> page = projectService.getProjectPage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (ProjectRespVO p : page.getList()) {
                        list.add(candidateMap("PROJECT", p.getId(), p.getNo(), p.getName(),
                                Map.of("status", p.getStatus(), "location", StrUtil.nullToEmpty(p.getLocation()))));
                    }
                }
            }
            case "WORKER" -> {
                WorkerPageReqVO req = new WorkerPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<WorkerRespVO> page = workerService.getWorkerPage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (WorkerRespVO w : page.getList()) {
                        Map<String, Object> extra = new LinkedHashMap<>();
                        extra.put("workTypeName", StrUtil.nullToEmpty(w.getWorkTypeName()));
                        extra.put("effectiveDailyWage", w.getEffectiveDailyWage());
                        extra.put("status", w.getStatus());
                        list.add(candidateMap("WORKER", w.getId(), w.getNo(), w.getName(), extra));
                    }
                }
            }
            case "TEAM" -> {
                TeamPageReqVO req = new TeamPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setProjectId(projectId);
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<TeamRespVO> page = teamService.getTeamPage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (TeamRespVO t : page.getList()) {
                        list.add(candidateMap("TEAM", t.getId(), t.getNo(), t.getName(),
                                Map.of("projectId", t.getProjectId() != null ? t.getProjectId() : 0L,
                                        "workTypeName", StrUtil.nullToEmpty(t.getWorkTypeName()))));
                    }
                }
            }
            case "SUPPLIER" -> {
                ErpSupplierPageReqVO req = new ErpSupplierPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<ErpSupplierDO> page = supplierService.getSupplierPage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (ErpSupplierDO s : page.getList()) {
                        list.add(candidateMap("SUPPLIER", s.getId(), "", s.getName(),
                                Map.of("supplierType", StrUtil.nullToEmpty(s.getSupplierType()),
                                        "contact", StrUtil.nullToEmpty(s.getContact()),
                                        "mobile", StrUtil.nullToEmpty(s.getMobile()))));
                    }
                }
            }
            case "CATALOG" -> {
                ErpPurchaseCatalogPageReqVO req = new ErpPurchaseCatalogPageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(0);
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<ErpPurchaseCatalogDO> page = purchaseCatalogService.getPurchaseCatalogPage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (ErpPurchaseCatalogDO c : page.getList()) {
                        Map<String, Object> extra = new LinkedHashMap<>();
                        extra.put("spec", StrUtil.nullToEmpty(c.getSpec()));
                        extra.put("unit", StrUtil.nullToEmpty(c.getUnit()));
                        extra.put("supplierId", c.getSupplierId());
                        extra.put("refUnitPrice", c.getRefUnitPrice());
                        list.add(candidateMap("CATALOG", c.getId(), c.getCode(), c.getName(), extra));
                    }
                }
            }
            case "PRICING_ITEM" -> {
                if (projectId != null) {
                    List<PricingItemSimpleRespVO> items = pricingItemService.getPricingItemSimpleList(
                            projectId, null, null, null, StrUtil.blankToDefault(kw, null));
                    if (CollUtil.isNotEmpty(items)) {
                        for (PricingItemSimpleRespVO item : items) {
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
                    req.setStatus(0);
                    req.setPageNo(1);
                    req.setPageSize(20);
                    PageResult<PricingItemRespVO> page = pricingItemService.getPricingItemPage(req);
                    if (page != null && CollUtil.isNotEmpty(page.getList())) {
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
                req.setStatus(CommonStatusEnum.ENABLE.getStatus());
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<ErpWarehouseDO> page = warehouseService.getWarehousePage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (ErpWarehouseDO w : page.getList()) {
                        if (projectWarehouseIds != null && !projectWarehouseIds.contains(w.getId())) {
                            continue;
                        }
                        list.add(candidateMap("WAREHOUSE", w.getId(), "", w.getName(),
                                Map.of("address", StrUtil.nullToEmpty(w.getAddress()),
                                        "defaultStatus", Boolean.TRUE.equals(w.getDefaultStatus()))));
                    }
                }
            }
            case "MACHINE" -> {
                MachinePageReqVO req = new MachinePageReqVO();
                req.setName(StrUtil.blankToDefault(kw, null));
                req.setStatus(0);
                req.setPageNo(1);
                req.setPageSize(20);
                PageResult<MachineRespVO> page = machineService.getMachinePage(req);
                if (page != null && CollUtil.isNotEmpty(page.getList())) {
                    for (MachineRespVO m : page.getList()) {
                        Map<String, Object> extra = new LinkedHashMap<>();
                        extra.put("model", StrUtil.nullToEmpty(m.getModel()));
                        extra.put("ownershipType", StrUtil.nullToEmpty(m.getOwnershipType()));
                        extra.put("defaultDailyRate", m.getDefaultDailyRate());
                        list.add(candidateMap("MACHINE", m.getId(), m.getNo(), m.getName(), extra));
                    }
                }
            }
            default -> {
            }
        }
        return list;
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
