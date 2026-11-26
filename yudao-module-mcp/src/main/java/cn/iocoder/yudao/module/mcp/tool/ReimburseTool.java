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
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimbursePayChannelEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.mcp.framework.support.*;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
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

    private final ErpFinReimburseService reimburseService;
    private final ErpWorkerService workerService;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;

    @Tool(name = "erp_create_reimburse_draft",
            description = "创建待审批报销单草稿（V52 快捷报销口径）。会交叉比对填报金额 amount 与网关识别的截图金额 ocrAmount：若不一致且 confirmAmountMismatch 未传 true，将拦截建单并返回 NEED_CONFIRM 与告警。")
    @McpAudit(toolName = "erp_create_reimburse_draft", module = "REIMBURSE", actionType = "WRITE", bizType = "REIMBURSE")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:create')")
    public McpToolResult erpCreateReimburseDraft(
            @ToolParam(required = false, description = "项目编号（为空表示公司公共费用）") Long projectId,
            @ToolParam(required = false, description = "实际消费日期（yyyy-MM-dd），留空默认今天") String expenseDate,
            @ToolParam(required = false, description = "报销人姓名（未传 claimantId 时必填）") String claimantName,
            @ToolParam(required = false, description = "报销人类型：WORKER/TEAM/EMPLOYEE/OTHER") String claimantType,
            @ToolParam(required = false, description = "报销人编号（如工人ID）") Long claimantId,
            @ToolParam(required = false, description = "费用类别：FUEL/PURCHASE_ADVANCE/WORKER_TRAVEL/MEAL/REPAIR/OFFICE/OTHER 等") String expenseCategory,
            @ToolParam(description = "报销金额（元，必须大于 0）") BigDecimal amount,
            @ToolParam(required = false, description = "网关从支付截图识别到的金额（元），用于与 amount 交叉校验") BigDecimal ocrAmount,
            @ToolParam(description = "摘要/事由") String summary,
            @ToolParam(required = false, description = "原私下支付方式：WECHAT/ALIPAY/PERSONAL_CARD/CASH") String originalPayChannel,
            @ToolParam(required = false, description = "本地支付截图/票据路径列表") List<String> receiptImagePaths,
            @ToolParam(required = false, description = "金额不一致时用户是否已明确确认仍按 amount 建单") Boolean confirmAmountMismatch,
            @ToolParam(required = false, description = "备注") String remark,
            @ToolParam(required = false, description = "可选幂等键") String idempotencyKey) {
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
        if (!ExpenseCategoryEnum.isValid(normalizedCategory)) {
            return McpToolResult.validationError("不支持的费用类别：" + expenseCategory);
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

        // 2. 自动解析报销人类型与默认字段（兼容 V52 快捷报销）
        ResolvedClaimant claimant = resolveClaimant(claimantType, claimantId, claimantName);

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
        reqVO.setSummary(summary.trim());
        reqVO.setAmount(amount);
        reqVO.setExpenseDate(expDate);
        reqVO.setReimburseDate(LocalDate.now());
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
        data.put("claimantName", claimant.claimantName());
        data.put("amount", amount);
        data.put("ocrAmount", ocrAmount);
        data.put("expenseCategory", normalizedCategory);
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

    @Tool(name = "erp_query_reimburses",
            description = "分页查询报销单据与审批/核销状态。")
    @McpAudit(toolName = "erp_query_reimburses", module = "REIMBURSE", actionType = "READ", bizType = "REIMBURSE")
    @PreAuthorize("@ss.hasPermission('erp:reimburse:query')")
    public McpToolResult erpQueryReimburses(
            @ToolParam(required = false, description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "报销人姓名（模糊匹配）") String claimantName,
            @ToolParam(required = false, description = "状态：0 待审批，10 已审批待付款，20 已报销，40 已作废") Integer status,
            @ToolParam(required = false, description = "页码，默认 1") Integer pageNo,
            @ToolParam(required = false, description = "每页条数，默认 20") Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        ReimbursePageReqVO reqVO = new ReimbursePageReqVO();
        reqVO.setProjectId(projectId);
        reqVO.setClaimantName(StrUtil.trimToNull(claimantName));
        reqVO.setStatus(status);
        reqVO.setPageNo(pageNo != null && pageNo > 0 ? pageNo : 1);
        reqVO.setPageSize(pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20);

        PageResult<ReimburseRespVO> page = reimburseService.getReimbursePage(reqVO);
        long total = page != null && page.getTotal() != null ? page.getTotal() : 0L;
        return McpToolResult.ok(
                "查询到报销单共 " + total + " 条",
                Map.of("total", total, "list", page != null ? page.getList() : Collections.emptyList()));
    }

    private ResolvedClaimant resolveClaimant(String rawType, Long rawId, String rawName) {
        String trimmedName = StrUtil.trimToNull(rawName);
        if (StrUtil.isNotBlank(rawType)) {
            String type = rawType.trim().toUpperCase(Locale.ROOT);
            if (!ReimburseApplicantTypeEnum.isValid(type)) {
                throw new IllegalArgumentException("不合法的报销人类型：" + rawType);
            }
            if (rawId == null && !ReimburseApplicantTypeEnum.OTHER.getType().equals(type) && trimmedName != null) {
                if (ReimburseApplicantTypeEnum.WORKER.getType().equals(type)) {
                    Long matchedWorkerId = findSingleWorkerIdByName(trimmedName);
                    if (matchedWorkerId != null) {
                        return new ResolvedClaimant(ReimburseApplicantTypeEnum.WORKER.getType(), matchedWorkerId, trimmedName);
                    }
                    return new ResolvedClaimant(ReimburseApplicantTypeEnum.OTHER.getType(), null, trimmedName);
                }
            }
            return new ResolvedClaimant(type, rawId, trimmedName);
        }
        if (rawId != null) {
            return new ResolvedClaimant(ReimburseApplicantTypeEnum.WORKER.getType(), rawId, trimmedName);
        }
        Long matchedWorkerId = findSingleWorkerIdByName(trimmedName);
        if (matchedWorkerId != null) {
            return new ResolvedClaimant(ReimburseApplicantTypeEnum.WORKER.getType(), matchedWorkerId, trimmedName);
        }
        return new ResolvedClaimant(ReimburseApplicantTypeEnum.OTHER.getType(), null, trimmedName);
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
                    .filter(w -> StrUtil.equalsIgnoreCase(w.getName(), name))
                    .toList();
            return exact.size() == 1 ? exact.get(0).getId() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private record ResolvedClaimant(String claimantType, Long claimantId, String claimantName) {
    }

}
