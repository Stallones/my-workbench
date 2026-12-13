package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileConfigDO;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import cn.iocoder.yudao.module.infra.service.file.FileConfigService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpContractPreviewServiceTest {

    private static final String PROXY_URL = "/admin-api/infra/file/36/get/20261213/%E5%90%88%E5%90%8C.pdf";
    private static final String LEGACY_MINIO_URL = "http://127.0.0.1:29000/my-workbench/20261122/%E5%90%88%E5%90%8C.pdf";

    @Mock
    private ErpContractService contractService;
    @Mock
    private FileService fileService;
    @Mock
    private FileConfigService fileConfigService;
    @Mock
    private FileClient masterClient;

    @InjectMocks
    private ErpContractPreviewService previewService;

    @AfterEach
    void cleanupCaches() throws IOException {
        deleteCacheForUrl(PROXY_URL);
        deleteCacheForUrl(LEGACY_MINIO_URL);
    }

    @Test
    void testPreviewFromInternalProxyUrl() throws Exception {
        byte[] pdfBytes = buildSamplePdf(2);
        ErpContractDO contract = new ErpContractDO();
        contract.setId(2L);
        contract.setFileUrl(PROXY_URL);

        when(contractService.validateContractExists(2L)).thenReturn(contract);
        when(fileService.getFileContent(36L, "20261213/合同.pdf")).thenReturn(pdfBytes);

        int pageCount = previewService.getPreviewPageCount(2L);
        assertEquals(2, pageCount);

        byte[] png = previewService.getPreviewPage(2L, 1, 1.5);
        assertTrue(png.length > 100);
        // PNG magic: 89 50 4E 47
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 0x50, png[1]);
        assertEquals((byte) 0x4E, png[2]);
        assertEquals((byte) 0x47, png[3]);
    }

    @Test
    void testPreviewFromLegacyMinioUrlViaMasterBucketFallback() throws Exception {
        byte[] pdfBytes = buildSamplePdf(1);
        ErpContractDO contract = new ErpContractDO();
        contract.setId(3L);
        contract.setFileUrl(LEGACY_MINIO_URL);

        S3FileClientConfig s3Config = new S3FileClientConfig();
        s3Config.setBucket("my-workbench");
        FileConfigDO configDO = FileConfigDO.builder().id(36L).config(s3Config).build();

        when(contractService.validateContractExists(3L)).thenReturn(contract);
        when(fileConfigService.getMasterFileClient()).thenReturn(masterClient);
        when(masterClient.getId()).thenReturn(36L);
        when(fileConfigService.getFileConfig(36L)).thenReturn(configDO);
        when(fileService.getFileContent(36L, "20261122/合同.pdf")).thenReturn(pdfBytes);

        assertEquals(1, previewService.getPreviewPageCount(3L));
    }

    private static byte[] buildSamplePdf(int pages) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document();
        PdfWriter.getInstance(doc, out);
        doc.open();
        for (int i = 1; i <= pages; i++) {
            doc.add(new Paragraph("Contract Preview Page " + i));
            if (i < pages) {
                doc.newPage();
            }
        }
        doc.close();
        return out.toByteArray();
    }

    private static void deleteCacheForUrl(String url) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String hash = HexFormat.of().formatHex(digest.digest(url.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
            Path dir = Paths.get(System.getProperty("java.io.tmpdir"), "yudao-contract-preview", hash);
            if (Files.exists(dir)) {
                try (Stream<Path> walk = Files.walk(dir)) {
                    for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

}
