package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpDocumentAttachmentServiceImpl} 与 STO-2 文件名归一化单元测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpDocumentAttachmentServiceImplTest {

    @InjectMocks
    private ErpDocumentAttachmentServiceImpl attachmentService;

    @Mock
    private ErpFinAttachmentMapper attachmentMapper;

    @Test
    void sto2_normalizeAndExtractFileName_handlesUrlsPlusEncodingAndTruncation() {
        String baseLong = "a".repeat(270);
        String urlWithQuery = "https://127.0.0.1:48080/admin-api/infra/file/36/get/sub/"
                + baseLong + ".pdf?Expires=12345&Signature=xyz#top";
        String extracted = ErpDocumentAttachmentService.extractFileNameFromUrl(urlWithQuery);
        assertThat(extracted).hasSize(255);
        assertThat(extracted).endsWith(".pdf");

        String plusUrl = "https://example.com/files/doc+name%202026.jpg?token=1";
        assertThat(ErpDocumentAttachmentService.extractFileNameFromUrl(plusUrl))
                .isEqualTo("doc+name 2026.jpg");

        String malformedPercent = "https://example.com/files/%E0%A4%A.png";
        assertThat(ErpDocumentAttachmentService.extractFileNameFromUrl(malformedPercent))
                .isEqualTo("%E0%A4%A.png");

        String explicitLong = "  " + "x".repeat(260) + ".very_long_extension_over_thirty_two_chars  ";
        String normalizedExplicit = ErpDocumentAttachmentService.normalizeFileName(explicitLong, plusUrl);
        assertThat(normalizedExplicit).hasSize(255);
        assertThat(normalizedExplicit).isEqualTo("x".repeat(255));

        assertThat(ErpDocumentAttachmentService.normalizeFileName("   ", plusUrl))
                .isEqualTo("doc+name 2026.jpg");
    }

    @Test
    void createAndAppendAndReplace_enforceBizTypeAndSto2() {
        doAnswer(invocation -> {
            ErpFinAttachmentDO att = invocation.getArgument(0);
            att.setId(901L);
            return 1;
        }).when(attachmentMapper).insert(any(ErpFinAttachmentDO.class));

        Long id = attachmentService.create(DocumentBizTypeConstants.WORK_LOG, 12L,
                DocumentAttachmentCreateReq.from(5L,
                        "http://localhost/admin-api/infra/file/36/get/" + "z".repeat(260) + ".jpg?sig=1",
                        null, 2048L, "现场照片"));
        assertThat(id).isEqualTo(901L);

        ArgumentCaptor<ErpFinAttachmentDO> captor = ArgumentCaptor.forClass(ErpFinAttachmentDO.class);
        verify(attachmentMapper).insert(captor.capture());
        assertThat(captor.getValue().getBizType()).isEqualTo(DocumentBizTypeConstants.WORK_LOG);
        assertThat(captor.getValue().getBizId()).isEqualTo(12L);
        assertThat(captor.getValue().getFileName()).hasSize(255).endsWith(".jpg");
        assertThat(captor.getValue().getFileSize()).isEqualTo(2048L);
        assertThat(captor.getValue().getRemark()).isEqualTo("现场照片");

        attachmentService.appendAll(DocumentBizTypeConstants.REWORK, 20L, Collections.emptyList());
        verify(attachmentMapper, never()).deleteByBiz(DocumentBizTypeConstants.REWORK, 20L);

        attachmentService.replaceAll(DocumentBizTypeConstants.CHANGE_ORDER, 33L, List.of(
                DocumentAttachmentCreateReq.from(6L, "https://example.com/sign.pdf", "签认单.pdf", 100L, null)));
        InOrder ordered = inOrder(attachmentMapper);
        ordered.verify(attachmentMapper).deleteByBiz(DocumentBizTypeConstants.CHANGE_ORDER, 33L);
        ordered.verify(attachmentMapper).insert(any(ErpFinAttachmentDO.class));
    }

    @Test
    void ownedLookupDeleteAndHasAttachments_workAsExpected() {
        ErpFinAttachmentDO reworkAtt = ErpFinAttachmentDO.builder()
                .id(77L).bizType(DocumentBizTypeConstants.REWORK).bizId(8L).fileName("defect.jpg").build();
        when(attachmentMapper.selectById(77L)).thenReturn(reworkAtt);
        when(attachmentMapper.selectById(88L)).thenReturn(null);

        assertThat(attachmentService.getOwnedAttachment(DocumentBizTypeConstants.REWORK, 77L))
                .isSameAs(reworkAtt);
        assertThat(attachmentService.getOwnedAttachment(DocumentBizTypeConstants.REIMBURSE, 77L))
                .isNull();
        assertThat(attachmentService.getOwnedAttachment(DocumentBizTypeConstants.REWORK, 88L))
                .isNull();

        when(attachmentMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, 9L))
                .thenReturn(List.of(reworkAtt));
        when(attachmentMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, 10L))
                .thenReturn(Collections.emptyList());
        assertThat(attachmentService.hasAttachments(DocumentBizTypeConstants.REIMBURSE, 9L)).isTrue();
        assertThat(attachmentService.hasAttachments(DocumentBizTypeConstants.REIMBURSE, 10L)).isFalse();
        assertThat(attachmentService.listByBiz(DocumentBizTypeConstants.REIMBURSE, 9L)).containsExactly(reworkAtt);

        attachmentService.deleteById(77L);
        attachmentService.deleteByBiz(DocumentBizTypeConstants.REWORK, 8L);
        verify(attachmentMapper).deleteById(77L);
        verify(attachmentMapper).deleteByBiz(DocumentBizTypeConstants.REWORK, 8L);
    }

    @Test
    void createAppendReplace_deduplicateByUrlAndPreferRicherMetadata() {
        ErpFinAttachmentDO existing = ErpFinAttachmentDO.builder()
                .id(501L).bizType(DocumentBizTypeConstants.REIMBURSE).bizId(1L)
                .fileUrl("https://example.com/dup.jpg").fileName("dup.jpg").build();
        when(attachmentMapper.selectByBizAndUrl(DocumentBizTypeConstants.REIMBURSE, 1L,
                "https://example.com/dup.jpg")).thenReturn(existing);

        Long id = attachmentService.create(DocumentBizTypeConstants.REIMBURSE, 1L,
                DocumentAttachmentCreateReq.from(null, "  https://example.com/dup.jpg  ", null, null, null));
        assertThat(id).isEqualTo(501L);
        verify(attachmentMapper, never()).insert(any(ErpFinAttachmentDO.class));

        when(attachmentMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, 2L))
                .thenReturn(List.of(existing));
        attachmentService.appendAll(DocumentBizTypeConstants.REIMBURSE, 2L, List.of(
                DocumentAttachmentCreateReq.from(null, "  ", null, null, null),
                DocumentAttachmentCreateReq.from(null, "https://example.com/dup.jpg", null, null, null),
                DocumentAttachmentCreateReq.from(null, "https://example.com/new.jpg", null, null, null),
                DocumentAttachmentCreateReq.from(99L, " https://example.com/new.jpg ", "receipt.jpg", 4096L, "票据")
        ));
        ArgumentCaptor<ErpFinAttachmentDO> captor = ArgumentCaptor.forClass(ErpFinAttachmentDO.class);
        verify(attachmentMapper).insert(captor.capture());
        assertThat(captor.getValue().getFileUrl()).isEqualTo("https://example.com/new.jpg");
        assertThat(captor.getValue().getFileId()).isEqualTo(99L);
        assertThat(captor.getValue().getFileName()).isEqualTo("receipt.jpg");
        assertThat(captor.getValue().getFileSize()).isEqualTo(4096L);
        assertThat(captor.getValue().getRemark()).isEqualTo("票据");

        ErpFinAttachmentDO a1 = ErpFinAttachmentDO.builder()
                .id(1L).bizType(DocumentBizTypeConstants.REIMBURSE).bizId(10L)
                .fileUrl("https://example.com/a1.jpg").build();
        ErpFinAttachmentDO a2 = ErpFinAttachmentDO.builder()
                .id(2L).bizType(DocumentBizTypeConstants.REIMBURSE).bizId(10L)
                .fileUrl("https://example.com/a2.jpg").build();
        ErpFinAttachmentDO b1 = ErpFinAttachmentDO.builder()
                .id(3L).bizType(DocumentBizTypeConstants.REIMBURSE).bizId(20L)
                .fileUrl("https://example.com/b1.jpg").build();
        when(attachmentMapper.selectListByBizIds(DocumentBizTypeConstants.REIMBURSE, List.of(10L, 20L)))
                .thenReturn(List.of(a1, a2, b1));

        assertThat(attachmentService.listUrlsByBizIds(DocumentBizTypeConstants.REIMBURSE, List.of(10L, 20L)))
                .containsEntry(10L, List.of("https://example.com/a1.jpg", "https://example.com/a2.jpg"))
                .containsEntry(20L, List.of("https://example.com/b1.jpg"));
    }

}
