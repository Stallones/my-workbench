package cn.iocoder.yudao.module.agent.service.runtime;

import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentPageContextVO;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager.StagedUploadImage;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.util.List;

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
                + "\n\n帮我核对这张报销单\n[本地图片路径: /tmp/a.jpg]";
        assertEquals(expected, withContext);

        String withoutContext = ErpAgentServiceImpl.buildUserTurnText("  帮我核对这张报销单  ", images, null);
        assertEquals("帮我核对这张报销单\n[本地图片路径: /tmp/a.jpg]", withoutContext);

        String imageOnlyWithContext = ErpAgentServiceImpl.buildUserTurnText("   ", images, ctx);
        assertEquals(ctx.formatReadOnlyPrefixBlock()
                + "\n\n请按该图片对应默认流程处理。\n[本地图片路径: /tmp/a.jpg]", imageOnlyWithContext);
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
    }

}
