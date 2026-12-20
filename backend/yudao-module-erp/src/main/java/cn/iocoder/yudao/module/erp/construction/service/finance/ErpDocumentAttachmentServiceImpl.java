package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * erp 单据附件单写者实现。
 */
@Service
public class ErpDocumentAttachmentServiceImpl implements ErpDocumentAttachmentService {

    private final ErpFinAttachmentMapper attachmentMapper;

    public ErpDocumentAttachmentServiceImpl(ErpFinAttachmentMapper attachmentMapper) {
        this.attachmentMapper = attachmentMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(String bizType, Long bizId, DocumentAttachmentCreateReq req) {
        String normalizedUrl = StrUtil.trimToNull(req.fileUrl());
        if (normalizedUrl == null) {
            return null;
        }
        ErpFinAttachmentDO existing = attachmentMapper.selectByBizAndUrl(bizType, bizId, normalizedUrl);
        if (existing != null) {
            return existing.getId();
        }
        ErpFinAttachmentDO attachment = ErpFinAttachmentDO.builder()
                .bizType(bizType)
                .bizId(bizId)
                .fileId(req.fileId())
                .fileUrl(normalizedUrl)
                .fileName(ErpDocumentAttachmentService.normalizeFileName(req.fileName(), normalizedUrl))
                .fileSize(req.fileSize())
                .remark(req.remark())
                .build();
        attachmentMapper.insert(attachment);
        return attachment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void appendAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs) {
        List<DocumentAttachmentCreateReq> deduplicated = deduplicateByUrl(reqs);
        if (deduplicated.isEmpty()) {
            return;
        }
        List<ErpFinAttachmentDO> existingList = attachmentMapper.selectListByBiz(bizType, bizId);
        Set<String> existingUrls = new HashSet<>();
        if (CollUtil.isNotEmpty(existingList)) {
            for (ErpFinAttachmentDO existing : existingList) {
                String url = StrUtil.trimToNull(existing.getFileUrl());
                if (url != null) {
                    existingUrls.add(url);
                }
            }
        }
        for (DocumentAttachmentCreateReq req : deduplicated) {
            String url = StrUtil.trimToNull(req.fileUrl());
            if (url == null || !existingUrls.add(url)) {
                continue;
            }
            insertNormalized(bizType, bizId, url, req);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs) {
        attachmentMapper.deleteByBiz(bizType, bizId);
        List<DocumentAttachmentCreateReq> deduplicated = deduplicateByUrl(reqs);
        for (DocumentAttachmentCreateReq req : deduplicated) {
            String url = StrUtil.trimToNull(req.fileUrl());
            if (url != null) {
                insertNormalized(bizType, bizId, url, req);
            }
        }
    }

    @Override
    public ErpFinAttachmentDO getOwnedAttachment(String bizType, Long attachmentId) {
        ErpFinAttachmentDO attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null || !Objects.equals(bizType, attachment.getBizType())) {
            return null;
        }
        return attachment;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteById(Long attachmentId) {
        attachmentMapper.deleteById(attachmentId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByBiz(String bizType, Long bizId) {
        attachmentMapper.deleteByBiz(bizType, bizId);
    }

    @Override
    public List<ErpFinAttachmentDO> listByBiz(String bizType, Long bizId) {
        return attachmentMapper.selectListByBiz(bizType, bizId);
    }

    @Override
    public Map<Long, List<ErpFinAttachmentDO>> listByBizIds(String bizType, Collection<Long> bizIds) {
        if (CollUtil.isEmpty(bizIds)) {
            return Collections.emptyMap();
        }
        List<ErpFinAttachmentDO> rows = attachmentMapper.selectListByBizIds(bizType, bizIds);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyMap();
        }
        Map<Long, List<ErpFinAttachmentDO>> grouped = new LinkedHashMap<>();
        for (ErpFinAttachmentDO row : rows) {
            grouped.computeIfAbsent(row.getBizId(), k -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    @Override
    public List<String> listUrlsByBiz(String bizType, Long bizId) {
        return extractUrls(listByBiz(bizType, bizId));
    }

    @Override
    public Map<Long, List<String>> listUrlsByBizIds(String bizType, Collection<Long> bizIds) {
        Map<Long, List<ErpFinAttachmentDO>> grouped = listByBizIds(bizType, bizIds);
        if (grouped.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<String>> result = new LinkedHashMap<>(grouped.size());
        grouped.forEach((bizId, list) -> result.put(bizId, extractUrls(list)));
        return result;
    }

    @Override
    public boolean hasAttachments(String bizType, Long bizId) {
        return CollUtil.isNotEmpty(attachmentMapper.selectListByBiz(bizType, bizId));
    }

    private void insertNormalized(String bizType, Long bizId, String normalizedUrl,
                                  DocumentAttachmentCreateReq req) {
        ErpFinAttachmentDO attachment = ErpFinAttachmentDO.builder()
                .bizType(bizType)
                .bizId(bizId)
                .fileId(req.fileId())
                .fileUrl(normalizedUrl)
                .fileName(ErpDocumentAttachmentService.normalizeFileName(req.fileName(), normalizedUrl))
                .fileSize(req.fileSize())
                .remark(req.remark())
                .build();
        attachmentMapper.insert(attachment);
    }

    /**
     * 按归一化 URL 去重并保持首次出现顺序；同 URL 多条输入时保留元数据更完整的条目。
     */
    private static List<DocumentAttachmentCreateReq> deduplicateByUrl(
            List<DocumentAttachmentCreateReq> reqs) {
        if (CollUtil.isEmpty(reqs)) {
            return Collections.emptyList();
        }
        Map<String, DocumentAttachmentCreateReq> byUrl = new LinkedHashMap<>();
        for (DocumentAttachmentCreateReq req : reqs) {
            if (req == null) {
                continue;
            }
            String url = StrUtil.trimToNull(req.fileUrl());
            if (url == null) {
                continue;
            }
            DocumentAttachmentCreateReq normalized = DocumentAttachmentCreateReq.from(
                    req.fileId(), url, req.fileName(), req.fileSize(), req.remark());
            DocumentAttachmentCreateReq prev = byUrl.get(url);
            if (prev == null || metadataScore(normalized) > metadataScore(prev)) {
                byUrl.put(url, normalized);
            }
        }
        return new ArrayList<>(byUrl.values());
    }

    private static int metadataScore(DocumentAttachmentCreateReq req) {
        int score = 0;
        if (req.fileId() != null) {
            score += 4;
        }
        if (StrUtil.isNotBlank(req.fileName())) {
            score += 2;
        }
        if (req.fileSize() != null) {
            score += 2;
        }
        if (StrUtil.isNotBlank(req.remark())) {
            score += 1;
        }
        return score;
    }

    private static List<String> extractUrls(List<ErpFinAttachmentDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        List<String> urls = new ArrayList<>(list.size());
        for (ErpFinAttachmentDO att : list) {
            String url = StrUtil.trimToNull(att.getFileUrl());
            if (url != null) {
                urls.add(url);
            }
        }
        return urls;
    }

}
