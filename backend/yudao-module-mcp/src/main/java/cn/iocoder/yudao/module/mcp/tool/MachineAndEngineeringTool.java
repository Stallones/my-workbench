package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder.EngChangeOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasurePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Group E：机械台班与工程计量/变更签证 MCP 工具
 */
@Component
@RequiredArgsConstructor
public class MachineAndEngineeringTool {

    private static final int MAX_SHIFT_BATCH_SIZE = 100;

    private final ErpMachineShiftService machineShiftService;
    private final ErpMachineShiftMapper machineShiftMapper;
    private final ErpMachineService machineService;
    private final ErpEngDailyMeasureService dailyMeasureService;
    private final ErpEngChangeOrderService changeOrderService;
    private final ErpPricingItemService pricingItemService;
    private final ErpContractMapper contractMapper;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpAiMemoryService memoryService;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;
    private final ErpConstructionLogService constructionLogService;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MachineShiftLineItem {
        private Long projectId;
        private Long machineId;
        private Long contractId;
        private String workDate;
        private BigDecimal shiftDays;
        private BigDecimal dailyRate;
        private Boolean overtimeConfirmed;
        private String overtimeReason;
        private String operatorName;
        private String workContent;
        private String remark;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyMeasureLineItem {
        private String workCategory;
        private String sourceMode;
        private Long pricingItemId;
        private String pricingKeyword;
        private String category;
        private String itemCode;
        private String itemName;
        private String material;
        private String materialGrade;
        private String connMethod;
        private String dn;
        private String spec;
        private String unit;
        private BigDecimal quantity;
        private BigDecimal priceFactor;
        private BigDecimal unitPrice;
        private String remark;
    }

    private record MachineDateKey(Long machineId, LocalDate workDate) {
    }

    private record ContractResolveResult(Long contractId, McpToolResult errorResult, String warning) {
        static ContractResolveResult ok(Long contractId, String warning) {
            return new ContractResolveResult(contractId, null, warning);
        }

        static ContractResolveResult error(McpToolResult errorResult) {
            return new ContractResolveResult(null, errorResult, null);
        }
    }

    public McpToolResult erpQueryMachineShifts(
            Long projectId,
            Long machineId,
            Long supplierId,
            Long contractId,
            String periodYm,
            Integer status,
            Boolean settled,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        MachineShiftPageReqVO req = new MachineShiftPageReqVO();
        req.setProjectId(projectId);
        req.setMachineId(machineId);
        req.setSupplierId(supplierId);
        req.setContractId(contractId);
        req.setPeriodYm(StrUtil.trimToNull(periodYm));
        req.setStatus(status);
        req.setSettled(settled);
        req.setWorkDate(parseDateRange(startDate, endDate));
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<MachineShiftRespVO> resultPage = machineShiftService.getShiftPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<MachineShiftRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到机械台班共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpQueryDailyMeasures(
            Long projectId,
            Long contractId,
            Long warehouseId,
            String keyword,
            String periodYm,
            Integer status,
            Boolean measured,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        EngDailyMeasurePageReqVO req = new EngDailyMeasurePageReqVO();
        req.setProjectId(projectId);
        req.setContractId(contractId);
        req.setWarehouseId(warehouseId);
        req.setNo(StrUtil.trimToNull(keyword));
        req.setPeriodYm(StrUtil.trimToNull(periodYm));
        req.setStatus(status);
        req.setMeasured(measured);
        req.setMeasureDate(parseDateRange(startDate, endDate));
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<EngDailyMeasureRespVO> resultPage = dailyMeasureService.getDailyMeasurePage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<EngDailyMeasureRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到每日计量单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    public McpToolResult erpQueryChangeOrders(
            Long projectId,
            Long contractId,
            String keyword,
            String changeType,
            String periodYm,
            Integer status,
            Boolean measured,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        return erpQueryChangeOrders(projectId, contractId, keyword, null, changeType, periodYm,
                status, measured, startDate, endDate, pageNo, pageSize);
    }

    public McpToolResult erpQueryChangeOrders(
            Long projectId,
            Long contractId,
            String keyword,
            String title,
            String changeType,
            String periodYm,
            Integer status,
            Boolean measured,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        EngChangeOrderPageReqVO req = new EngChangeOrderPageReqVO();
        req.setProjectId(projectId);
        req.setContractId(contractId);
        req.setNo(StrUtil.trimToNull(keyword));
        req.setTitle(StrUtil.trimToNull(title));
        req.setChangeType(StrUtil.trimToNull(changeType));
        req.setPeriodYm(StrUtil.trimToNull(periodYm));
        req.setStatus(status);
        req.setMeasured(measured);
        req.setOccurDate(parseDateRange(startDate, endDate));
        req.setPageNo(page);
        req.setPageSize(size);

        PageResult<EngChangeOrderRespVO> resultPage = changeOrderService.getChangeOrderPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<EngChangeOrderRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        return McpToolResult.ok("查询到变更签证单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    private static LocalDate[] parseDateRange(String startDate, String endDate) {
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start == null && end == null) {
            return null;
        }
        return new LocalDate[]{
                start != null ? start : LocalDate.of(2000, 1, 1),
                end != null ? end : LocalDate.of(2099, 12, 31)
        };
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpBatchRecordMachineShifts(
            Long projectId,
            String workDate,
            List<MachineShiftLineItem> shifts,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_batch_record_machine_shifts", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (CollUtil.isEmpty(shifts)) {
            return McpToolResult.validationError("台班明细 shifts 不能为空");
        }
        if (shifts.size() > MAX_SHIFT_BATCH_SIZE) {
            return McpToolResult.validationError("单次批量录入台班最多支持 " + MAX_SHIFT_BATCH_SIZE + " 行，当前传入 " + shifts.size() + " 行");
        }
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        LocalDate defaultDate = McpToolSupport.parseDate(workDate, LocalDate.now());

        Map<Long, MachineRespVO> machineCache = new HashMap<>();
        List<MachineShiftSaveReqVO> voList = new ArrayList<>(shifts.size());
        Map<MachineDateKey, List<MachineShiftSaveReqVO>> groupedByMachineDate = new LinkedHashMap<>();
        Long firstResolvedProjectId = projectId;

        for (int i = 0; i < shifts.size(); i++) {
            MachineShiftLineItem line = shifts.get(i);
            int lineNo = i + 1;
            if (line == null) {
                return McpToolResult.validationError("第 " + lineNo + " 行台班明细不能为空");
            }
            Long resolvedProjectId = line.getProjectId() != null ? line.getProjectId() : projectId;
            if (resolvedProjectId == null) {
                return McpToolResult.validationError("第 " + lineNo + " 行缺少项目编号 projectId");
            }
            if (firstResolvedProjectId == null) {
                firstResolvedProjectId = resolvedProjectId;
                McpAuditContext.setProjectId(resolvedProjectId);
            }
            if (line.getMachineId() == null) {
                return McpToolResult.validationError("第 " + lineNo + " 行机械编号 machineId 不能为空");
            }
            if (line.getShiftDays() == null || line.getShiftDays().signum() <= 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行台班天数 shiftDays 必须大于 0");
            }
            LocalDate lineDate = McpToolSupport.parseDate(line.getWorkDate(), defaultDate);

            BigDecimal dailyRate = line.getDailyRate();
            if (dailyRate == null) {
                MachineRespVO machine = machineCache.computeIfAbsent(line.getMachineId(), machineService::getMachine);
                if (machine == null) {
                    return McpToolResult.validationError("第 " + lineNo + " 行机械(" + line.getMachineId() + ")不存在");
                }
                dailyRate = machine.getDefaultDailyRate();
                if (dailyRate == null) {
                    return McpToolResult.validationError(
                            "第 " + lineNo + " 行机械(" + line.getMachineId() + ")未设置默认日租单价且未传入 dailyRate");
                }
            }
            if (dailyRate.signum() < 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行日租单价 dailyRate 不能为负");
            }

            MachineShiftSaveReqVO vo = new MachineShiftSaveReqVO();
            vo.setProjectId(resolvedProjectId);
            vo.setMachineId(line.getMachineId());
            vo.setContractId(line.getContractId());
            vo.setWorkDate(lineDate);
            vo.setShiftDays(line.getShiftDays());
            vo.setDailyRate(dailyRate);
            vo.setOvertimeConfirmed(line.getOvertimeConfirmed());
            vo.setOvertimeReason(StrUtil.trimToNull(line.getOvertimeReason()));
            vo.setOperatorName(StrUtil.trimToNull(line.getOperatorName()));
            vo.setWorkContent(StrUtil.trimToNull(line.getWorkContent()));
            vo.setRemark(StrUtil.trimToNull(line.getRemark()));
            voList.add(vo);

            groupedByMachineDate
                    .computeIfAbsent(new MachineDateKey(line.getMachineId(), lineDate), k -> new ArrayList<>())
                    .add(vo);
        }

        List<String> warnings = new ArrayList<>();
        for (Map.Entry<MachineDateKey, List<MachineShiftSaveReqVO>> entry : groupedByMachineDate.entrySet()) {
            MachineDateKey key = entry.getKey();
            List<ErpMachineShiftDO> existingList = machineShiftMapper != null
                    ? machineShiftMapper.selectListByMachineAndDate(key.machineId(), key.workDate())
                    : Collections.emptyList();
            BigDecimal existingDays = BigDecimal.ZERO;
            if (CollUtil.isNotEmpty(existingList)) {
                for (ErpMachineShiftDO exist : existingList) {
                    if (exist.getShiftDays() != null) {
                        existingDays = existingDays.add(exist.getShiftDays());
                    }
                }
            }
            BigDecimal batchDays = BigDecimal.ZERO;
            for (MachineShiftSaveReqVO item : entry.getValue()) {
                batchDays = batchDays.add(item.getShiftDays());
            }
            BigDecimal totalDays = existingDays.add(batchDays);
            if (totalDays.compareTo(BigDecimal.ONE) > 0) {
                boolean allConfirmed = entry.getValue().stream().allMatch(
                        it -> Boolean.TRUE.equals(it.getOvertimeConfirmed()) && StrUtil.isNotBlank(it.getOvertimeReason()));
                if (!allConfirmed) {
                    return McpToolResult.validationError(String.format(
                            "机械(%d)在 %s 同日累计台班将达到 %s 天（库内已有 %s 天 + 本次 %s 天），超过 1.0 天；"
                                    + "请向用户核实确认后，为该组每一行设置 overtimeConfirmed=true 并填写 overtimeReason 再提交",
                            key.machineId(),
                            key.workDate(),
                            totalDays.stripTrailingZeros().toPlainString(),
                            existingDays.stripTrailingZeros().toPlainString(),
                            batchDays.stripTrailingZeros().toPlainString()));
                }
                String reason = entry.getValue().get(0).getOvertimeReason();
                String warning = String.format(
                        "机械(%d)在 %s 同日累计台班 %s 天（已有 %s 天 + 本次 %s 天）已确认超台班：%s",
                        key.machineId(),
                        key.workDate(),
                        totalDays.stripTrailingZeros().toPlainString(),
                        existingDays.stripTrailingZeros().toPlainString(),
                        batchDays.stripTrailingZeros().toPlainString(),
                        reason);
                warnings.add(warning);
                McpAuditContext.addWarning(warning);
            }
        }

        List<Long> ids = machineShiftService.batchCreateShifts(voList);
        Long firstId = CollUtil.isNotEmpty(ids) ? ids.get(0) : null;
        MachineShiftRespVO firstShift = firstId != null ? machineShiftService.getShift(firstId) : null;
        String firstNo = firstShift != null ? StrUtil.nullToEmpty(firstShift.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.MACHINE_SHIFT, firstId, firstNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.MACHINE_SHIFT, firstId, firstNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shiftIds", ids);
        data.put("firstShiftId", firstId);
        data.put("firstShiftNo", firstNo);
        data.put("count", ids != null ? ids.size() : 0);
        data.put("status", firstShift != null ? firstShift.getStatus() : 0);

        McpToolResult result = McpToolResult.ok(
                String.format("已批量创建 %d 条机械台班草稿（首单 %s，待人工确认）",
                        ids != null ? ids.size() : 0,
                        StrUtil.blankToDefault(firstNo, firstId != null ? "#" + firstId : "")),
                bizRef,
                data,
                warnings);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_batch_record_machine_shifts", idempotencyKey, result);
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCreateDailyMeasureDraft(
            Long projectId,
            Long contractId,
            Long warehouseId,
            String measureDate,
            List<DailyMeasureLineItem> items,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_create_daily_measure_draft", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (CollUtil.isEmpty(items)) {
            return McpToolResult.validationError("每日计量明细 items 不能为空");
        }
        McpAuditContext.setProjectId(projectId);
        LocalDate parsedDate = McpToolSupport.parseDate(measureDate, LocalDate.now());

        ContractResolveResult contractResolved = resolveOwnerContractId(projectId, contractId);
        if (contractResolved.errorResult() != null) {
            return contractResolved.errorResult();
        }
        Long resolvedContractId = contractResolved.contractId();

        Long resolvedWarehouseId = OwnerSuppliedTool.resolveWarehouseId(projectWarehouseMapper, projectId, warehouseId);
        if (resolvedWarehouseId == null) {
            return McpToolResult.validationError("未指定现场仓编号 warehouseId 且项目下无默认现场仓");
        }

        List<String> warnings = new ArrayList<>();
        if (StrUtil.isNotBlank(contractResolved.warning())) {
            warnings.add(contractResolved.warning());
            McpAuditContext.addWarning(contractResolved.warning());
        }

        List<EngDailyMeasureItemSaveReqVO> reqItems = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            DailyMeasureLineItem line = items.get(i);
            int lineNo = i + 1;
            if (line == null || line.getQuantity() == null || line.getQuantity().signum() <= 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行计量数量 quantity 必须大于 0");
            }
            String workCategory = StrUtil.isBlank(line.getWorkCategory())
                    ? "NEW_INSTALL"
                    : line.getWorkCategory().trim().toUpperCase(Locale.ROOT);
            if (!"NEW_INSTALL".equals(workCategory) && !"DEMOLITION".equals(workCategory)) {
                return McpToolResult.validationError("第 " + lineNo + " 行作业分类 workCategory 不合法：" + line.getWorkCategory());
            }
            String sourceMode = StrUtil.isBlank(line.getSourceMode())
                    ? "PRICING"
                    : line.getSourceMode().trim().toUpperCase(Locale.ROOT);
            if (!"PRICING".equals(sourceMode) && !"CUSTOM".equals(sourceMode)) {
                return McpToolResult.validationError("第 " + lineNo + " 行来源模式 sourceMode 不合法：" + line.getSourceMode());
            }
            if ("NEW_INSTALL".equals(workCategory) && "CUSTOM".equals(sourceMode)) {
                return McpToolResult.validationError("第 " + lineNo + " 行装新作业 NEW_INSTALL 仅支持 PRICING 计价清单模式");
            }

            Long resolvedPricingId = line.getPricingItemId();
            if ("PRICING".equals(sourceMode) && resolvedPricingId == null) {
                if (StrUtil.isBlank(line.getPricingKeyword())) {
                    return McpToolResult.validationError("第 " + lineNo + " 行 PRICING 模式必须提供 pricingItemId 或 pricingKeyword");
                }
                OwnerSuppliedTool.PricingResolveResult resolved = OwnerSuppliedTool.resolvePricingItemByKeyword(
                        memoryService, pricingItemService, projectId, resolvedContractId, line.getPricingKeyword(), lineNo);
                if (resolved.errorResult() != null) {
                    return resolved.errorResult();
                }
                resolvedPricingId = resolved.pricingItemId();
            }
            if ("CUSTOM".equals(sourceMode)) {
                if (StrUtil.isBlank(line.getItemName()) || StrUtil.isBlank(line.getUnit()) || line.getUnitPrice() == null) {
                    return McpToolResult.validationError("第 " + lineNo + " 行 CUSTOM 模式必须提供 itemName、unit 和 unitPrice");
                }
                if (line.getUnitPrice().signum() < 0) {
                    return McpToolResult.validationError("第 " + lineNo + " 行单价 unitPrice 不能为负");
                }
            }

            EngDailyMeasureItemSaveReqVO itemVO = new EngDailyMeasureItemSaveReqVO();
            itemVO.setWorkCategory(workCategory);
            itemVO.setSourceMode(sourceMode);
            itemVO.setPricingItemId(resolvedPricingId);
            itemVO.setCategory(StrUtil.trimToNull(line.getCategory()));
            itemVO.setItemCode(StrUtil.trimToNull(line.getItemCode()));
            itemVO.setItemName(StrUtil.trimToNull(line.getItemName()));
            itemVO.setMaterial(StrUtil.trimToNull(line.getMaterial()));
            itemVO.setMaterialGrade(StrUtil.trimToNull(line.getMaterialGrade()));
            itemVO.setConnMethod(StrUtil.trimToNull(line.getConnMethod()));
            itemVO.setDn(StrUtil.trimToNull(line.getDn()));
            itemVO.setSpec(StrUtil.trimToNull(line.getSpec()));
            itemVO.setUnit(StrUtil.trimToNull(line.getUnit()));
            itemVO.setQuantity(line.getQuantity());
            itemVO.setPriceFactor(line.getPriceFactor());
            itemVO.setUnitPrice(line.getUnitPrice());
            itemVO.setRemark(StrUtil.trimToNull(line.getRemark()));
            reqItems.add(itemVO);
        }

        EngDailyMeasureSaveReqVO reqVO = new EngDailyMeasureSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setContractId(resolvedContractId);
        reqVO.setWarehouseId(resolvedWarehouseId);
        reqVO.setMeasureDate(parsedDate);
        reqVO.setRemark(StrUtil.trimToNull(remark));
        reqVO.setItems(reqItems);

        Long id = dailyMeasureService.createDailyMeasure(reqVO);
        EngDailyMeasureRespVO detail = dailyMeasureService.getDailyMeasureDetail(id);
        String no = detail != null ? StrUtil.nullToEmpty(detail.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.DAILY_MEASURE, id, no);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.DAILY_MEASURE, id, no);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("dailyMeasureId", id);
        data.put("no", no);
        data.put("projectId", projectId);
        data.put("contractId", resolvedContractId);
        data.put("warehouseId", resolvedWarehouseId);
        data.put("measureDate", parsedDate.toString());
        data.put("status", detail != null ? detail.getStatus() : 0);
        data.put("totalAmount", detail != null ? detail.getTotalAmount() : null);
        data.put("itemCount", reqItems.size());

        McpToolResult result = McpToolResult.ok(
                String.format("已创建每日计量草稿单 %s（共 %d 行，待人工确认）",
                        StrUtil.blankToDefault(no, "#" + id), reqItems.size()),
                bizRef,
                data,
                warnings);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_create_daily_measure_draft", idempotencyKey, result);
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCreateChangeOrderDraft(
            Long projectId,
            Long contractId,
            String occurDate,
            String changeType,
            String title,
            String workContent,
            BigDecimal workerCount,
            BigDecimal workHours,
            BigDecimal hourlyRate,
            BigDecimal totalAmount,
            String reason,
            List<String> sitePhotoPaths,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_create_change_order_draft", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (StrUtil.isBlank(workContent)) {
            return McpToolResult.validationError("工作内容 workContent 不能为空");
        }
        if (workerCount != null && workerCount.signum() < 0) {
            return McpToolResult.validationError("工人数 workerCount 不能为负");
        }
        if (workHours != null && workHours.signum() < 0) {
            return McpToolResult.validationError("总工时 workHours 不能为负");
        }
        if (hourlyRate != null && hourlyRate.signum() < 0) {
            return McpToolResult.validationError("工时单价 hourlyRate 不能为负");
        }
        McpAuditContext.setProjectId(projectId);
        LocalDate parsedDate = McpToolSupport.parseDate(occurDate, LocalDate.now());

        ContractResolveResult contractResolved = resolveOwnerContractId(projectId, contractId);
        if (contractResolved.errorResult() != null) {
            return contractResolved.errorResult();
        }
        Long resolvedContractId = contractResolved.contractId();

        List<String> warnings = new ArrayList<>();
        if (StrUtil.isNotBlank(contractResolved.warning())) {
            warnings.add(contractResolved.warning());
            McpAuditContext.addWarning(contractResolved.warning());
        }

        // 校验与合同解析通过后再入库照片，避免产生孤儿文件
        List<McpMediaIngestService.IngestedMedia> ingested = mediaIngestService.ingestBatch(
                sitePhotoPaths, DocumentBizTypeConstants.CHANGE_ORDER);
        List<String> imageUrls = null;
        List<EngChangeOrderAttachmentSaveReqVO> attachments = null;
        if (CollUtil.isNotEmpty(ingested)) {
            imageUrls = new ArrayList<>(ingested.size());
            attachments = new ArrayList<>(ingested.size());
            for (McpMediaIngestService.IngestedMedia media : ingested) {
                imageUrls.add(media.getFileUrl());
                EngChangeOrderAttachmentSaveReqVO att = new EngChangeOrderAttachmentSaveReqVO();
                att.setFileId(media.getFileId());
                att.setFileUrl(media.getFileUrl());
                att.setFileName(media.getFileName());
                att.setFileSize(media.getFileSize());
                attachments.add(att);
            }
        }

        String resolvedChangeType = StrUtil.isBlank(changeType)
                ? "SITE_VISA"
                : changeType.trim().toUpperCase(Locale.ROOT);

        EngChangeOrderSaveReqVO reqVO = new EngChangeOrderSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setContractId(resolvedContractId);
        reqVO.setOccurDate(parsedDate);
        reqVO.setChangeType(resolvedChangeType);
        reqVO.setTitle(StrUtil.trimToNull(title));
        reqVO.setWorkContent(workContent.trim());
        reqVO.setWorkerCount(workerCount);
        reqVO.setWorkHours(workHours);
        reqVO.setHourlyRate(hourlyRate);
        reqVO.setTotalAmount(totalAmount);
        reqVO.setReason(StrUtil.trimToNull(reason));
        reqVO.setImageUrls(imageUrls);
        reqVO.setAttachments(attachments);
        reqVO.setRemark(StrUtil.trimToNull(remark));

        Long id = changeOrderService.createChangeOrder(reqVO);
        EngChangeOrderRespVO detail = changeOrderService.getChangeOrderDetail(id);
        String no = detail != null ? StrUtil.nullToEmpty(detail.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.CHANGE_ORDER, id, no);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.CHANGE_ORDER, id, no);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("changeOrderId", id);
        data.put("no", no);
        data.put("projectId", projectId);
        data.put("contractId", resolvedContractId);
        data.put("occurDate", parsedDate.toString());
        data.put("changeType", resolvedChangeType);
        data.put("status", detail != null ? detail.getStatus() : 0);
        data.put("totalAmount", detail != null ? detail.getTotalAmount() : totalAmount);
        data.put("imageUrls", imageUrls != null ? imageUrls : Collections.emptyList());

        McpToolResult result = McpToolResult.ok(
                String.format("已创建变更签证草稿单 %s（照片 %d 张，待人工确认）",
                        StrUtil.blankToDefault(no, "#" + id),
                        ingested.size()),
                bizRef,
                data,
                warnings);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_create_change_order_draft", idempotencyKey, result);
    }

    public McpToolResult erpQueryConstructionLogs(
            Long projectId,
            String startDate,
            String endDate,
            String logNo,
            String keyword,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        ConstructionLogPageReqVO req = new ConstructionLogPageReqVO();
        req.setProjectId(projectId);
        req.setLogNo(StrUtil.trimToNull(logNo));
        req.setKeyword(StrUtil.trimToNull(keyword));
        if (start != null || end != null) {
            req.setLogDate(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        req.setPageNo(page);
        req.setPageSize(size);
        PageResult<ConstructionLogRespVO> resultPage = constructionLogService.getConstructionLogPage(req);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<ConstructionLogRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        data.put("items", items);
        return McpToolResult.ok("查询到施工日志共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCreateConstructionLog(
            Long projectId,
            String logDate,
            String logNo,
            String engineeringName,
            String constructionUnit,
            Integer workerCount,
            Integer managerCount,
            String machineryDesc,
            List<String> weatherTypes,
            String tempMin,
            String tempMax,
            String dailyArrivalText,
            String overallProgress,
            String todayWorkSummary,
            String tomorrowWorkPlan,
            String coordinationIssues,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(
                idempotencyService, "erp_create_construction_log", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        McpAuditContext.setProjectId(projectId);
        LocalDate parsedDate = McpToolSupport.parseDate(logDate, LocalDate.now());

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setLogDate(parsedDate);
        reqVO.setLogNo(StrUtil.trimToNull(logNo));
        reqVO.setEngineeringName(StrUtil.trimToNull(engineeringName));
        reqVO.setConstructionUnit(StrUtil.trimToNull(constructionUnit));
        reqVO.setWorkerCount(workerCount);
        reqVO.setManagerCount(managerCount);
        reqVO.setMachineryDesc(machineryDesc);
        reqVO.setWeatherTypes(weatherTypes);
        reqVO.setTempMin(StrUtil.trimToNull(tempMin));
        reqVO.setTempMax(StrUtil.trimToNull(tempMax));
        reqVO.setDailyArrivalText(dailyArrivalText);
        reqVO.setOverallProgress(overallProgress);
        reqVO.setTodayWorkSummary(todayWorkSummary);
        reqVO.setTomorrowWorkPlan(tomorrowWorkPlan);
        reqVO.setCoordinationIssues(coordinationIssues);
        reqVO.setSourceType("AI");
        reqVO.setRemark(remark);

        Long id = constructionLogService.createConstructionLog(reqVO);
        ConstructionLogRespVO detail = constructionLogService.getConstructionLog(id);
        return buildConstructionLogWriteResult("已保存施工日志", detail, idempotencyKey, "erp_create_construction_log");
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpUpdateConstructionLog(
            Long id,
            Long projectId,
            String logDate,
            String logNo,
            String engineeringName,
            String constructionUnit,
            Integer workerCount,
            Integer managerCount,
            String machineryDesc,
            List<String> weatherTypes,
            String tempMin,
            String tempMax,
            String dailyArrivalText,
            String overallProgress,
            String todayWorkSummary,
            String tomorrowWorkPlan,
            String coordinationIssues,
            String remark,
            String idempotencyKey) {
        if (id == null) {
            return McpToolResult.validationError("修改施工日志必须传入 id");
        }
        ConstructionLogRespVO existing = constructionLogService.getConstructionLog(id);
        Long resolvedProjectId = projectId != null ? projectId : existing.getProjectId();
        McpAuditContext.setProjectId(resolvedProjectId);
        LocalDate parsedDate = McpToolSupport.parseDate(logDate, existing.getLogDate());

        ConstructionLogSaveReqVO reqVO = new ConstructionLogSaveReqVO();
        reqVO.setId(id);
        reqVO.setProjectId(resolvedProjectId);
        reqVO.setLogDate(parsedDate);
        reqVO.setLogNo(StrUtil.trimToNull(logNo));
        reqVO.setEngineeringName(StrUtil.trimToNull(engineeringName));
        reqVO.setConstructionUnit(StrUtil.trimToNull(constructionUnit));
        reqVO.setWorkerCount(workerCount != null ? workerCount : existing.getWorkerCount());
        reqVO.setManagerCount(managerCount != null ? managerCount : existing.getManagerCount());
        reqVO.setMachineryDesc(machineryDesc);
        reqVO.setWeatherTypes(weatherTypes != null ? weatherTypes : existing.getWeatherTypes());
        reqVO.setTempMin(tempMin);
        reqVO.setTempMax(tempMax);
        reqVO.setDailyArrivalText(dailyArrivalText);
        reqVO.setOverallProgress(overallProgress);
        reqVO.setTodayWorkSummary(todayWorkSummary);
        reqVO.setTomorrowWorkPlan(tomorrowWorkPlan);
        reqVO.setCoordinationIssues(coordinationIssues);
        reqVO.setRemark(remark);

        constructionLogService.updateConstructionLog(reqVO);
        ConstructionLogRespVO detail = constructionLogService.getConstructionLog(id);
        return buildConstructionLogWriteResult("已更新施工日志", detail, idempotencyKey, "erp_update_construction_log");
    }

    private McpToolResult buildConstructionLogWriteResult(String prefix,
                                                        ConstructionLogRespVO detail,
                                                        String idempotencyKey,
                                                        String toolKey) {
        Long id = detail.getId();
        String logNo = StrUtil.blankToDefault(detail.getLogNo(), "#" + id);
        McpAuditContext.setBizRef("CONSTRUCTION_LOG", id, logNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef("CONSTRUCTION_LOG", id, logNo);

        int materialCount = detail.getMaterialCount() != null
                ? detail.getMaterialCount()
                : (detail.getMaterials() != null ? detail.getMaterials().size() : 0);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("constructionLogId", id);
        data.put("id", id);
        data.put("projectId", detail.getProjectId());
        data.put("logNo", detail.getLogNo());
        data.put("logDate", detail.getLogDate() != null ? detail.getLogDate().toString() : null);
        data.put("engineeringName", detail.getEngineeringName());
        data.put("constructionUnit", detail.getConstructionUnit());
        data.put("dailyArrivalText", detail.getDailyArrivalText());
        data.put("materialCount", materialCount);
        data.put("sourceType", detail.getSourceType());
        data.put("pdfUrl", "/admin-api/erp/construction-log/export-pdf?id=" + id);

        McpToolResult result = McpToolResult.ok(
                String.format("%s %s（日期 %s，汇总材料 %d 项，可在施工日志页面预览并导出 PDF）",
                        prefix, logNo, detail.getLogDate(), materialCount),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, toolKey, idempotencyKey, result);
    }

    private ContractResolveResult resolveOwnerContractId(Long projectId, Long requestedContractId) {
        if (requestedContractId != null) {
            return ContractResolveResult.ok(requestedContractId, null);
        }
        List<ErpContractDO> allContracts = contractMapper != null
                ? contractMapper.selectListByProjectId(projectId)
                : Collections.emptyList();
        List<ErpContractDO> effectiveOwnerContracts = new ArrayList<>();
        if (CollUtil.isNotEmpty(allContracts)) {
            for (ErpContractDO c : allContracts) {
                if (c == null) {
                    continue;
                }
                boolean effective = Objects.equals(c.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus());
                boolean isOwnerSide = ContractTypeEnum.OWNER.getType().equals(c.getContractType())
                        || ContractTypeEnum.SUPPLEMENT.getType().equals(c.getContractType());
                if (effective && isOwnerSide) {
                    effectiveOwnerContracts.add(c);
                }
            }
        }
        if (effectiveOwnerContracts.isEmpty()) {
            return ContractResolveResult.error(McpToolResult.validationError(
                    "项目 " + projectId + " 下未找到已生效的业主合同（OWNER/SUPPLEMENT），请先确认合同状态或显式传入 contractId"));
        }
        if (effectiveOwnerContracts.size() == 1) {
            return ContractResolveResult.ok(effectiveOwnerContracts.get(0).getId(), null);
        }

        // 多份生效业主/补充合同时，若唯一存在 1 份主合同（OWNER），优先选用并附告警；否则返回 AMBIGUOUS
        List<ErpContractDO> mainContracts = effectiveOwnerContracts.stream()
                .filter(c -> ContractTypeEnum.OWNER.getType().equals(c.getContractType()))
                .toList();
        if (mainContracts.size() == 1) {
            ErpContractDO main = mainContracts.get(0);
            String warning = String.format("项目 %d 存在 %d 份生效业主/补充合同，已自动优先选用主合同 %s（%s）",
                    projectId, effectiveOwnerContracts.size(),
                    StrUtil.blankToDefault(main.getNo(), "#" + main.getId()),
                    StrUtil.nullToEmpty(main.getName()));
            return ContractResolveResult.ok(main.getId(), warning);
        }

        List<Map<String, Object>> candidates = effectiveOwnerContracts.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("no", StrUtil.nullToEmpty(c.getNo()));
            m.put("name", StrUtil.nullToEmpty(c.getName()));
            m.put("contractType", StrUtil.nullToEmpty(c.getContractType()));
            m.put("status", c.getStatus());
            return m;
        }).toList();
        return ContractResolveResult.error(McpToolResult.ambiguous(
                "项目 " + projectId + " 存在 " + effectiveOwnerContracts.size() + " 份生效业主/补充合同且主合同不唯一，请确认具体 contractId",
                candidates));
    }

}
