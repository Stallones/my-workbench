package cn.iocoder.yudao.module.infra.service.file;

import cn.iocoder.yudao.module.infra.controller.admin.file.vo.file.FilePresignedUrlRespVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileServiceImplTest {

    @Mock
    private FileConfigService fileConfigService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private FileClient fileClient;

    @InjectMocks
    private FileServiceImpl fileService;

    @Test
    void testCreateFile_privateS3ReturnsAndPersistsProxyUrlWithChineseName() throws Exception {
        byte[] content = "plain text".getBytes(StandardCharsets.UTF_8);
        when(fileConfigService.getMasterFileClient()).thenReturn(fileClient);
        when(fileClient.getId()).thenReturn(36L);
        when(fileClient.isPrivateS3Access()).thenReturn(true);
        when(fileClient.upload(any(), anyString(), anyString()))
                .thenReturn("http://prod-minio:9000/my-workbench/long-presigned?X-Amz-Signature=abc");

        String returnedUrl = fileService.createFile(content, "发票说明.txt", "reimburse", "text/plain");

        ArgumentCaptor<FileDO> captor = ArgumentCaptor.forClass(FileDO.class);
        verify(fileMapper).insert(captor.capture());
        FileDO inserted = captor.getValue();

        assertEquals(inserted.getUrl(), returnedUrl);
        assertTrue(returnedUrl.startsWith("/admin-api/infra/file/36/get/reimburse/"));
        assertTrue(returnedUrl.endsWith("/%E5%8F%91%E7%A5%A8%E8%AF%B4%E6%98%8E.txt"));
    }

    @Test
    void testCreateFile_publicS3KeepsDirectUrl() throws Exception {
        byte[] content = "plain text".getBytes(StandardCharsets.UTF_8);
        String directUrl = "http://127.0.0.1:9000/my-workbench/20261213/demo.txt";
        when(fileConfigService.getMasterFileClient()).thenReturn(fileClient);
        when(fileClient.getId()).thenReturn(36L);
        when(fileClient.isPrivateS3Access()).thenReturn(false);
        when(fileClient.upload(any(), anyString(), anyString())).thenReturn(directUrl);

        String returnedUrl = fileService.createFile(content, "demo.txt", null, "text/plain");

        ArgumentCaptor<FileDO> captor = ArgumentCaptor.forClass(FileDO.class);
        verify(fileMapper).insert(captor.capture());
        assertEquals(directUrl, returnedUrl);
        assertEquals(directUrl, captor.getValue().getUrl());
    }

    @Test
    void testPresignPutUrl_privateS3UsesProxyVisitUrl() {
        when(fileConfigService.getMasterFileClient()).thenReturn(fileClient);
        when(fileClient.getId()).thenReturn(36L);
        when(fileClient.isPrivateS3Access()).thenReturn(true);
        when(fileClient.presignPutUrl(anyString())).thenReturn("http://prod-minio:9000/put-presigned");

        FilePresignedUrlRespVO resp = fileService.presignPutUrl("合同清单.pdf", "contract");

        assertEquals("http://prod-minio:9000/put-presigned", resp.getUploadUrl());
        assertTrue(resp.getUrl().startsWith("/admin-api/infra/file/36/get/contract/"));
        assertTrue(resp.getUrl().endsWith("/%E5%90%88%E5%90%8C%E6%B8%85%E5%8D%95.pdf"));
    }

}
