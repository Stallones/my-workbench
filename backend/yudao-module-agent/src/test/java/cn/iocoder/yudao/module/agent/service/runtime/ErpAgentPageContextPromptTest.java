package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentPageContextVO;
import cn.iocoder.yudao.module.agent.dal.dataobject.session.ErpAgentTurnLogDO;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager.StagedUploadImage;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class ErpAgentPageContextPromptTest {

    @Test
    void buildUserTurnTextShouldPrependPrefixBlockAndPreserveImages() {
        AgentPageContextVO ctx = AgentPageContextVO.builder()
                .routePath("/erp/finance/reimburse")
                .routeTitle("报销单管理")
                .docType("REIMBURSE")
                .docId(42L)
                .docNo("BX-042")
                .build();
        List<StagedUploadImage> images = List.of(
                new StagedUploadImage("a.jpg", "/tmp/a.jpg", "https://example.com/a.jpg", "image/jpeg", "AAA")
        );

        String withContext = ErpAgentServiceImpl.buildUserTurnText("  帮我核对这张报销单  ", images, ctx);
        String expected = ctx.formatReadOnlyPrefixBlock()
                + "\n\n帮我核对这张报销单";
        assertEquals(expected, withContext);

        String withoutContext = ErpAgentServiceImpl.buildUserTurnText("  帮我核对这张报销单  ", images, null);
        assertEquals("帮我核对这张报销单", withoutContext);

        String imageOnlyWithContext = ErpAgentServiceImpl.buildUserTurnText("   ", images, ctx);
        assertEquals(ctx.formatReadOnlyPrefixBlock()
                + "\n\n请按该图片对应默认流程处理。", imageOnlyWithContext);
    }

    @Test
    void buildUserMsgShouldPlaceImageLabelImmediatelyBeforeMatchingImageBlock() {
        List<StagedUploadImage> images = List.of(
                new StagedUploadImage("a.jpg", "/tmp/a.jpg", "https://example.com/a.jpg", "image/jpeg", "AAA"),
                new StagedUploadImage("b\n.png", "/tmp/b.png", "https://example.com/b.png", "image/png", "BBB")
        );

        Msg msg = ErpAgentServiceImpl.buildUserMsg("核对五张送货单", images, List.of("IMG_7", "IMG_8"));

        List<ContentBlock> blocks = msg.getContent();
        assertEquals(5, blocks.size());
        assertEquals("核对五张送货单", ((TextBlock) blocks.get(0)).getText());
        assertEquals("[图片 IMG_7: a.jpg]", ((TextBlock) blocks.get(1)).getText());
        assertInstanceOf(ImageBlock.class, blocks.get(2));
        assertEquals("[图片 IMG_8: b .png]", ((TextBlock) blocks.get(3)).getText());
        assertInstanceOf(ImageBlock.class, blocks.get(4));
    }

    @Test
    void sessionImageHandlesShouldReuseExistingSessionNumbersAndAppendNewImages() {
        ErpAgentTurnLogDO priorUser = ErpAgentTurnLogDO.builder()
                .role("user")
                .mediaUrls(List.of("https://example.com/1.jpg", "https://example.com/2.jpg"))
                .build();
        ErpAgentTurnLogDO priorAssistant = ErpAgentTurnLogDO.builder()
                .role("assistant")
                .mediaUrls(List.of("https://example.com/ignored.jpg"))
                .build();
        List<StagedUploadImage> current = List.of(
                new StagedUploadImage("2.jpg", "/tmp/2.jpg", "https://example.com/2.jpg", "image/jpeg", "B"),
                new StagedUploadImage("3.jpg", "/tmp/3.jpg", "https://example.com/3.jpg", "image/jpeg", "C")
        );

        ErpAgentServiceImpl.SessionImageHandles handles =
                ErpAgentServiceImpl.allocateSessionImageHandles(List.of(priorUser, priorAssistant), current);

        assertEquals(List.of("IMG_2", "IMG_3"), handles.currentImageHandles());
        assertEquals(Map.of(
                "IMG_1", "https://example.com/1.jpg",
                "IMG_2", "https://example.com/2.jpg",
                "IMG_3", "https://example.com/3.jpg"), handles.handleToFileUrl());
    }

    @Test
    void buildUserTurnTextWithEmptyContextShouldStayUnchanged() {
        AgentPageContextVO empty = AgentPageContextVO.builder().build();
        assertEquals("查看项目列表", ErpAgentServiceImpl.buildUserTurnText("查看项目列表", List.of(), empty));
        assertEquals("查看项目列表", ErpAgentServiceImpl.buildUserTurnText("查看项目列表", List.of(), null));
    }

    @Test
    void systemPromptShouldRemainByteForByteIdenticalRegardlessOfPageContext() {
        ErpResourceCatalog catalog = Mockito.mock(ErpResourceCatalog.class);
        when(catalog.renderIndexMarkdown()).thenReturn("# ERP 资源索引\n- PROJECT\n- REIMBURSE");
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(catalog);

        String before = promptBuilder.buildSystemPrompt(2L);
        AgentPageContextVO ctx = AgentPageContextVO.builder()
                .routePath("/erp/finance/reimburse")
                .routeTitle("报销单详情")
                .docType("REIMBURSE")
                .docId(99L)
                .docNo("BX-99")
                .build();
        assertFalse(ctx.formatReadOnlyPrefixBlock().isEmpty());
        String after = promptBuilder.buildSystemPrompt(2L);

        assertArrayEquals(before.getBytes(StandardCharsets.UTF_8), after.getBytes(StandardCharsets.UTF_8));
        assertFalse(after.contains("BX-99"));
        assertFalse(after.contains("/erp/finance/reimburse"));
    }

    @Test
    void systemPromptShouldMatchCurrentReimburseAndPurchaseWorkflow() {
        ErpResourceCatalog catalog = Mockito.mock(ErpResourceCatalog.class);
        when(catalog.renderIndexMarkdown()).thenReturn("# ERP 资源索引");
        ErpAgentPromptBuilder promptBuilder = new ErpAgentPromptBuilder(catalog);

        String prompt = promptBuilder.buildSystemPrompt(2L);
        assertFalse(prompt.contains("已移除支付渠道与报销人类型"));
        assertFalse(prompt.contains("停在待审核入库 status=10"));
        assertTrue(prompt.contains("claimantType"));
        assertTrue(prompt.contains("待审核采购订单 status=10"));
        assertTrue(prompt.contains("会话短句柄 `IMG_n`"));
        assertFalse(prompt.contains("直接将用户消息中的本地图片路径"));
    }

}
