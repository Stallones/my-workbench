package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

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
        ErpFinAttachmentDO attachment = ErpFinAttachmentDO.builder()
                .bizType(bizType)
                .bizId(bizId)
                .fileId(req.fileId())
                .fileUrl(req.fileUrl())
                .fileName(ErpDocumentAttachmentService.normalizeFileName(req.fileName(), req.fileUrl()))
                .fileSize(req.fileSize())
                .remark(req.remark())
                .build();
        attachmentMapper.insert(attachment);
        return attachment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void appendAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs) {
        if (CollUtil.isEmpty(reqs)) {
            return;
        }
        for (DocumentAttachmentCreateReq req : reqs) {
            create(bizType, bizId, req);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void replaceAll(String bizType, Long bizId, List<DocumentAttachmentCreateReq> reqs) {
        attachmentMapper.deleteByBiz(bizType, bizId);
        appendAll(bizType, bizId, reqs);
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
    public boolean hasAttachments(String bizType, Long bizId) {
        return CollUtil.isNotEmpty(attachmentMapper.selectListByBiz(bizType, bizId));
    }

}
