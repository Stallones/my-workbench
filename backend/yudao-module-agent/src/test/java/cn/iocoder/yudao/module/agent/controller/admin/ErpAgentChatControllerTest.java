package cn.iocoder.yudao.module.agent.controller.admin;

import cn.iocoder.yudao.module.agent.service.runtime.ErpAgentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ErpAgentChatControllerTest {

    private ErpAgentService erpAgentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        erpAgentService = mock(ErpAgentService.class);
        ErpAgentChatController controller = new ErpAgentChatController();
        ReflectionTestUtils.setField(controller, "erpAgentService", erpAgentService);
        ReflectionTestUtils.setField(controller, "objectMapper", new ObjectMapper());
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void streamChat_rejectsOversizedPageContextAsJson400EvenWithEventStreamAccept() throws Exception {
        String oversized = "{\"routePath\":\"/" + "a".repeat(510) + "\"}";

        mockMvc.perform(multipart("/erp/ai/agent/chat/stream")
                        .param("message", "test")
                        .param("pageContext", oversized)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("pageContext 长度不能超过 500 个字符"));

        verifyNoInteractions(erpAgentService);
    }

    @Test
    void streamChat_rejectsInvalidRoutePathAsJson400EvenWithEventStreamAccept() throws Exception {
        String invalid = "{\"routePath\":\"../etc/passwd\"}";

        mockMvc.perform(multipart("/erp/ai/agent/chat/stream")
                        .param("message", "test")
                        .param("pageContext", invalid)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(400));

        verifyNoInteractions(erpAgentService);
    }

}
