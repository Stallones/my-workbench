package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimbursePayChannelEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.mcp.framework.support.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Group C：报销登记 MCP 工具（目标 2：支付截图交叉核对 + 建待审批报销草稿）
 */
@Component
@RequiredArgsConstructor
public class ReimburseTool {

    private static final Set<String> ACTIVE_PRESET_CATEGORIES = Set.of(
            ExpenseCategoryEnum.MEAL.getCategory(),
            ExpenseCategoryEnum.HOTEL.getCategory(),
            ExpenseCategoryEnum.PURCHASE_ADVANCE.getCategory(),
            ExpenseCategoryEnum.REPAIR.getCategory(),
            ExpenseCategoryEnum.FUEL.getCategory(),
            ExpenseCategoryEnum.TRAVEL.getCategory(),
            ExpenseCategoryEnum.OTHER.getCategory());

    private final ErpFinReimburseService reimburseService;
    private final ErpWorkerService workerService;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;

    public McpToolResult erpCreateReimburseDraft(
            Long projectId,
            String expenseDate,
            String claimantName,
            String claimantType,
            Long claimantId,
            String expenseCategory,
            BigDecimal amount,
            BigDecimal ocrAmount,
            String summary,
            String originalPayChannel,
            List<String> receiptImagePaths,
            Boolean confirmAmountMismatch,
            String remark,
            String idempotencyKey) {
        return erpCreateReimburseDraft(projectId, expenseDate, claimantName, claimantType, claimantId,
                expenseCategory, amount, ocrAmount, summary, originalPayChannel, null,
                receiptImagePaths, confirmAmountMismatch, null, null, remark, idempotencyKey);
    }

    public McpToolResult erpCreateReimburseDraft(
            Long projectId,
            String expenseDate,
            String claimantName,
            String claimantType,
            Long claimantId,
            String expenseCategory,
            BigDecimal amount,
            BigDecimal ocrAmount,
            String summary,
            String originalPayChannel,
            Boolean payWithSalary,
            List<String> receiptImagePaths,
            Boolean confirmAmountMismatch,
            String remark,
            String idempotencyKey) {
        return erpCreateReimburseDraft(projectId, expenseDate, claimantName, claimantType, claimantId,
                expenseCategory, amount, ocrAmount, summary, originalPayChannel, payWithSalary,
                receiptImagePaths, confirmAmountMismatch, null, null, remark, idempotencyKey);
    }

    public McpToolResult erpCreateReimburseDraft(
            Long projectId,
            String expenseDate,
            String claimantName,
            String claimantType,
            Long claimantId,
            String expenseCategory,
            BigDecimal amount,
            BigDecimal ocrAmount,
            String summary,
            String originalPayChannel,
            Boolean payWithSalary,
            List<String> receiptImagePaths,
            Boolean confirmAmountMismatch,
            Long machineId,
            Boolean allowIncludedOverride,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_create_reimburse_draft", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return McpToolResult.validationError("报销金额 amount 必须大于 0");
        }
        if (StrUtil.isBlank(summary)) {
            return McpToolResult.validationError("报销摘要/事由 summary 不能为空");
        }
        if (StrUtil.isBlank(claimantName) && claimantId == null) {
            return McpToolResult.validationError("报销人姓名 claimantName 与报销人编号 claimantId 不能同时为空");
        }

        LocalDate expDate = McpToolSupport.parseDate(expenseDate, LocalDate.now());
        String normalizedCategory = StrUtil.isBlank(expenseCategory)
                ? ExpenseCategoryEnum.OTHER.getCategory()
                : expenseCategory.trim().toUpperCase(Locale.ROOT);
        if (!ACTIVE_PRESET_CATEGORIES.contains(normalizedCategory)) {
            return McpToolResult.validationError(
                    "不支持的费用类别：" + expenseCategory + "（当前仅支持 V57 预设 7 类：MEAL 吃饭 / HOTEL 住宿 / PURCHASE_ADVANCE 采购 / REPAIR 机械维修或机械用油 / FUEL 车辆加油 / TRAVEL 路费 / OTHER 其他）");
        }
        if (machineId != null && machineId <= 0) {
            return McpToolResult.validationError("关联机械编号 machineId 必须大于 0");
        }

        String normalizedChannel = null;
        if (StrUtil.isNotBlank(originalPayChannel)) {
            normalizedChannel = originalPayChannel.trim().toUpperCase(Locale.ROOT);
            if (!ReimbursePayChannelEnum.isValid(normalizedChannel)) {
                return McpToolResult.validationError("不支持的支付渠道：" + originalPayChannel);
            }
        }

        // 1. 交叉校验口述/填报金额与截图识别金额 ocrAmount
        List<String> warnings = new ArrayList<>();
        if (ocrAmount != null && amount.compareTo(ocrAmount) != 0) {
            BigDecimal diff = amount.subtract(ocrAmount).abs();
            String warning = String.format("报销填报金额(%s元)与支付截图识别金额(%s元)不一致，差额 %s 元",
                    amount.toPlainString(), ocrAmount.toPlainString(), diff.toPlainString());
            warnings.add(warning);
            McpAuditContext.addWarning(warning);
            if (!Boolean.TRUE.equals(confirmAmountMismatch)) {
                Map<String, Object> confirmData = new LinkedHashMap<>();
                confirmData.put("amount", amount);
                confirmData.put("ocrAmount", ocrAmount);
                confirmData.put("difference", diff);
                confirmData.put("summary", summary.trim());
                return McpToolResult.needConfirm(
                        "报销金额（" + amount.toPlainString() + "元）与截图识别金额（" + ocrAmount.toPlainString() + "元）不一致，请向用户确认后再传入 confirmAmountMismatch=true 提交建单",
                        null,
                        confirmData,
                        null,
                        warnings);
            }
        }

        // 2. 自动解析报销人类型与随工资发放校验
        ResolvedClaimant claimant;
        try {
            claimant = resolveClaimant(claimantType, claimantId, claimantName);
        } catch (IllegalArgumentException ex) {
            return McpToolResult.validationError(ex.getMessage());
        }
        boolean salaryFlag = Boolean.TRUE.equals(payWithSalary);
        if (salaryFlag) {
            if (projectId == null) {
                return McpToolResult.validationError("随工资发放（payWithSalary=true）时必须指定项目编号 projectId");
            }
            if (!ReimburseApplicantTypeEnum.WORKER.getType().equals(claimant.claimantType())
                    || claimant.claimantId() == null) {
                return McpToolResult.validationError("随工资发放（payWithSalary=true）仅支持已关联系统的工人档案，当前报销人「"
                        + StrUtil.blankToDefault(claimant.claimantName(), "") + "」未匹配到系统工人");
            }
        }

        // 3. 安全入库支付截图并同时回填 proofImages 与 attachments
        List<McpMediaIngestService.IngestedMedia> ingested = mediaIngestService.ingestBatch(
                receiptImagePaths, DocumentBizTypeConstants.REIMBURSE);
        List<String> proofImages = null;
        List<ReimburseAttachmentSaveReqVO> attachments = null;
        if (CollUtil.isNotEmpty(ingested)) {
            proofImages = new ArrayList<>(ingested.size());
            attachments = new ArrayList<>(ingested.size());
            for (McpMediaIngestService.IngestedMedia media : ingested) {
                proofImages.add(media.getFileUrl());
                ReimburseAttachmentSaveReqVO att = new ReimburseAttachmentSaveReqVO();
                att.setFileId(media.getFileId());
                att.setFileUrl(media.getFileUrl());
                att.setFileName(media.getFileName());
                att.setFileSize(media.getFileSize());
                attachments.add(att);
            }
        }

        ReimburseSaveReqVO reqVO = new ReimburseSaveReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setApplicantType(claimant.claimantType());
        reqVO.setApplicantId(claimant.claimantId() != null ? claimant.claimantId() : 0L);
        reqVO.setClaimantType(claimant.claimantType());
        reqVO.setClaimantId(claimant.claimantId());
        reqVO.setClaimantName(claimant.claimantName());
        reqVO.setExpenseCategory(normalizedCategory);
        reqVO.setMachineId(machineId);
        reqVO.setAllowIncludedOverride(Boolean.TRUE.equals(allowIncludedOverride));
        reqVO.setSummary(summary.trim());
        reqVO.setAmount(amount);
        reqVO.setExpenseDate(expDate);
        reqVO.setReimburseDate(expDate);
        reqVO.setPayWithSalary(salaryFlag);
        reqVO.setOriginalPayChannel(normalizedChannel);
        reqVO.setProofImages(proofImages);
        reqVO.setAttachments(attachments);
        reqVO.setRemark(StrUtil.trimToNull(remark));

        Long reimburseId = reimburseService.createReimburse(reqVO);
        ReimburseRespVO created = reimburseService.getReimburse(reimburseId);
        String reimburseNo = created != null ? StrUtil.nullToEmpty(created.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.REIMBURSE, reimburseId, reimburseNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.REIMBURSE, reimburseId, reimburseNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reimburseId", reimburseId);
        data.put("reimburseNo", reimburseNo);
        data.put("status", created != null ? created.getStatus() : 0);
        data.put("projectId", projectId);
        data.put("expenseDate", expDate.toString());
        data.put("claimantName", claimant.claimantName());
        data.put("amount", amount);
        data.put("ocrAmount", ocrAmount);
        data.put("expenseCategory", normalizedCategory);
        data.put("machineId", machineId);
        data.put("allowIncludedOverride", Boolean.TRUE.equals(allowIncludedOverride));
        data.put("payWithSalary", salaryFlag);
        data.put("proofImages", proofImages != null ? proofImages : Collections.emptyList());

        McpToolResult result = McpToolResult.ok(
                String.format("已生成待审批报销单 %s（报销人：%s，金额：%s 元，事由：%s，凭证 %d 张）",
                        StrUtil.blankToDefault(reimburseNo, "#" + reimburseId),
                        claimant.claimantName(),
                        amount.toPlainString(),
                        summary.trim(),
                        ingested.size()),
                bizRef,
                data,
                warnings);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_create_reimburse_draft", idempotencyKey, result);
    }

    public McpToolResult erpQueryReimburses(
            Long projectId,
            String claimantName,
            Integer status,
            Integer pageNo,
            Integer pageSize) {
        return erpQueryReimburses(projectId, claimantName, status, null, null, null, pageNo, pageSize);
    }

    public McpToolResult erpQueryReimburses(
            Long projectId,
            String claimantName,
            Integer status,
            String expenseCategory,
            String startDate,
            String endDate,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;

        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setClaimantName(StrUtil.trimToNull(claimantName));
        reqVO.setStatus(status);
        reqVO.setExpenseCategory(StrUtil.trimToNull(expenseCategory));
        LocalDate start = McpToolSupport.parseDate(startDate, null);
        LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start != null || end != null) {
            reqVO.setExpenseDate(new LocalDate[]{
                    start != null ? start : LocalDate.of(2000, 1, 1),
                    end != null ? end : LocalDate.of(2099, 12, 31)
            });
        }
        reqVO.setPageNo(page);
        reqVO.setPageSize(size);

        PageResult<ReimburseRespVO> resultPage = reimburseService.getReimbursePage(reqVO);
        long total = resultPage != null && resultPage.getTotal() != null ? resultPage.getTotal() : 0L;
        List<ReimburseRespVO> items = resultPage != null && resultPage.getList() != null
                ? resultPage.getList() : Collections.emptyList();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", total);
        data.put("pageNo", page);
        data.put("pageSize", size);
        data.put("items", items);
        return McpToolResult.ok("查询到报销单共 " + total + " 条（本页返回 " + items.size() + " 条）", data);
    }

    private ResolvedClaimant resolveClaimant(String rawType, Long rawId, String rawName) {
        String trimmedName = StrUtil.trimToNull(rawName);
        if (StrUtil.isNotBlank(rawType)) {
            String type = rawType.trim().toUpperCase(Locale.ROOT);
            if (!ReimburseApplicantTypeEnum.isValid(type)) {
                throw new IllegalArgumentException("不合法的报销人类型：" + rawType);
            }
            if (ReimburseApplicantTypeEnum.OTHER.getType().equals(type)) {
                if (trimmedName == null) {
                    throw new IllegalArgumentException("第三方人员必须手写 claimantName，claimantId 留空");
                }
                return new ResolvedClaimant(type, null, trimmedName);
            }
            if (rawId != null) {
                return ReimburseApplicantTypeEnum.WORKER.getType().equals(type)
                        ? resolveWorkerClaimant(rawId, trimmedName)
                        : new ResolvedClaimant(type, rawId, trimmedName);
            }
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(type) && trimmedName != null) {
                Long matchedWorkerId = findSingleWorkerIdByName(trimmedName);
                if (matchedWorkerId != null) {
                    return new ResolvedClaimant(type, matchedWorkerId, trimmedName);
                }
                throw new IllegalArgumentException("未找到唯一同名工人；报销人若为第三方人员，请传 claimantType=OTHER 并手写 claimantName");
            }
            throw new IllegalArgumentException("报销人类型 " + type + " 必须提供 claimantId");
        }
        if (rawId != null) {
            return resolveWorkerClaimant(rawId, trimmedName);
        }
        Long matchedWorkerId = findSingleWorkerIdByName(trimmedName);
        if (matchedWorkerId != null) {
            return new ResolvedClaimant(ReimburseApplicantTypeEnum.WORKER.getType(), matchedWorkerId, trimmedName);
        }
        return new ResolvedClaimant(ReimburseApplicantTypeEnum.OTHER.getType(), null, trimmedName);
    }

    private ResolvedClaimant resolveWorkerClaimant(Long workerId, String rawName) {
        ErpWorkerDO worker = workerService != null ? workerService.validateWorkerExists(workerId) : null;
        String workerName = worker != null ? StrUtil.trimToNull(worker.getName()) : null;
        if (workerName != null && rawName != null && !StrUtil.equals(rawName, workerName)) {
            throw new IllegalArgumentException("报销人姓名「" + rawName + "」与 claimantId=" + workerId
                    + " 对应工人「" + workerName + "」不一致，请核对后重试");
        }
        String effectiveName = rawName != null ? rawName : workerName;
        if (StrUtil.isBlank(effectiveName)) {
            throw new IllegalArgumentException("无法确定报销人姓名，请传入 claimantName 或有效的 claimantId");
        }
        return new ResolvedClaimant(ReimburseApplicantTypeEnum.WORKER.getType(), workerId, effectiveName);
    }

    private Long findSingleWorkerIdByName(String name) {
        if (StrUtil.isBlank(name) || workerService == null) {
            return null;
        }
        try {
            WorkerPageReqVO req = new WorkerPageReqVO();
            req.setName(name);
            req.setPageNo(1);
            req.setPageSize(5);
            PageResult<WorkerRespVO> page = workerService.getWorkerPage(req);
            if (page == null || CollUtil.isEmpty(page.getList())) {
                return null;
            }
            List<WorkerRespVO> exact = page.getList().stream()
                    .filter(w -> StrUtil.equals(StrUtil.trim(w.getName()), name))
                    .toList();
            return exact.size() == 1 ? exact.get(0).getId() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private record ResolvedClaimant(String claimantType, Long claimantId, String claimantName) {
    }

}
