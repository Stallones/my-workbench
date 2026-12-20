package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * erp 单据附件单写者服务（承载 STO-2 文件名归一化、按 URL 去重、批量读取与 bizType 归属语义）。
 */
public interface ErpDocumentAttachmentService {

    int FILE_NAME_MAX_LEN = 255;

    Long create(String bizType, Long bizId, DocumentAttachmentCreateReq req);

    void appendAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs);

    void replaceAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs);

    /**
     * 读取并校验附件归属；不存在或 bizType 不匹配时返回 null。
     */
    ErpFinAttachmentDO getOwnedAttachment(String bizType, Long attachmentId);

    void deleteById(Long attachmentId);

    void deleteByBiz(String bizType, Long bizId);

    List<ErpFinAttachmentDO> listByBiz(String bizType, Long bizId);

    Map<Long, List<ErpFinAttachmentDO>> listByBizIds(String bizType, Collection<Long> bizIds);

    List<String> listUrlsByBiz(String bizType, Long bizId);

    Map<Long, List<String>> listUrlsByBizIds(String bizType, Collection<Long> bizIds);

    boolean hasAttachments(String bizType, Long bizId);

    /**
     * 从访问地址中提取可读文件名，去除 query/fragment 并按 STO-2 截断至 255 字符。
     */
    static String extractFileNameFromUrl(String rawUrl) {
        if (StrUtil.isBlank(rawUrl)) {
            return "";
        }
        String pathPart = rawUrl.trim();
        int queryIndex = pathPart.indexOf('?');
        if (queryIndex >= 0) {
            pathPart = pathPart.substring(0, queryIndex);
        }
        int fragmentIndex = pathPart.indexOf('#');
        if (fragmentIndex >= 0) {
            pathPart = pathPart.substring(0, fragmentIndex);
        }
        while (pathPart.endsWith("/") && pathPart.length() > 1) {
            pathPart = pathPart.substring(0, pathPart.length() - 1);
        }
        String segment = StrUtil.contains(pathPart, '/')
                ? StrUtil.subAfter(pathPart, '/', true)
                : pathPart;
        String decoded = safeUrlDecode(segment);
        return truncateFileName(decoded, FILE_NAME_MAX_LEN);
    }

    /**
     * 归一化附件文件名：显式文件名优先，否则从 fileUrl 提取，并按 STO-2 截断至 255 字符（保留扩展名）。
     */
    static String normalizeFileName(String fileName, String fileUrl) {
        String candidate = StrUtil.isNotBlank(fileName)
                ? fileName.trim()
                : extractFileNameFromUrl(fileUrl);
        return truncateFileName(candidate, FILE_NAME_MAX_LEN);
    }

    private static String safeUrlDecode(String segment) {
        if (StrUtil.isBlank(segment)) {
            return "";
        }
        try {
            return URLDecoder.decode(segment.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            return segment;
        }
    }

    private static String truncateFileName(String name, int maxLen) {
        if (name == null || name.length() <= maxLen) {
            return name;
        }
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
            String ext = name.substring(dotIndex);
            if (ext.length() <= 32 && maxLen > ext.length()) {
                return name.substring(0, maxLen - ext.length()) + ext;
            }
        }
        return name.substring(0, maxLen);
    }

}
