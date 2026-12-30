package cn.iocoder.yudao.module.erp.service.purchase;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.service.finance.DocumentAttachmentCreateReq;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 采购单据附件辅助工具：统一处理 proofImages 与历史 fileUrl 的归一化、回退与同步请求转换。
 */
public final class PurchaseAttachmentSupport {

    private PurchaseAttachmentSupport() {
    }

    /**
     * 归一化保存请求中的附件地址列表。
     * <ul>
     *   <li>若 {@code proofImages != null}：以该列表为准（去空、去重、保序；允许空列表表示清空）</li>
     *   <li>否则若 {@code fileUrl} 非空：包装为单元素列表（兼容旧客户端）</li>
     *   <li>否则：返回 {@code null}，表示未显式变更附件（新增时视为无附件）</li>
     * </ul>
     */
    public static List<String> resolveIncomingUrls(List<String> proofImages, String fileUrl) {
        if (proofImages != null) {
            return normalizeUrls(proofImages);
        }
        String trimmedFileUrl = StrUtil.trimToNull(fileUrl);
        if (trimmedFileUrl != null) {
            return List.of(trimmedFileUrl);
        }
        return null;
    }

    /**
     * 归一化保存请求中的支付截图地址列表。
     * <ul>
     *   <li>若 {@code paymentProofImages != null}：以该列表为准（去空、去重、保序；允许空列表表示清空）</li>
     *   <li>若为 {@code null}：表示未显式传入该字段，调用方不改动既有支付截图</li>
     * </ul>
     */
    public static List<String> resolveIncomingPaymentProofUrls(List<String> paymentProofImages) {
        if (paymentProofImages == null) {
            return null;
        }
        return normalizeUrls(paymentProofImages);
    }

    public static List<String> normalizeUrls(List<String> urls) {
        if (CollUtil.isEmpty(urls)) {
            return Collections.emptyList();
        }
        Set<String> deduplicated = new LinkedHashSet<>();
        for (String url : urls) {
            String trimmed = StrUtil.trimToNull(url);
            if (trimmed != null) {
                deduplicated.add(trimmed);
            }
        }
        return deduplicated.isEmpty() ? Collections.emptyList() : new ArrayList<>(deduplicated);
    }

    public static String firstUrlOrNull(List<String> urls) {
        return CollUtil.isEmpty(urls) ? null : urls.get(0);
    }

    public static List<String> resolveDisplayUrls(List<String> storedUrls, String fallbackFileUrl) {
        List<String> normalized = normalizeUrls(storedUrls);
        if (!normalized.isEmpty()) {
            return normalized;
        }
        String trimmedFallback = StrUtil.trimToNull(fallbackFileUrl);
        return trimmedFallback != null ? List.of(trimmedFallback) : Collections.emptyList();
    }

    public static List<DocumentAttachmentCreateReq> toCreateReqs(List<String> urls) {
        if (CollUtil.isEmpty(urls)) {
            return Collections.emptyList();
        }
        return urls.stream()
                .map(url -> new DocumentAttachmentCreateReq(
                        null,
                        url,
                        ErpDocumentAttachmentService.extractFileNameFromUrl(url),
                        null,
                        null))
                .toList();
    }

}
