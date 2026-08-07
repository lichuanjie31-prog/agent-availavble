package com.youkeda.assistant.channel.web.conversation;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebConversationControllerTest {

    private final WebConversationService service = mock(WebConversationService.class);
    private final WebResourceAccessService accessService = new WebResourceAccessService();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new WebConversationController(service, accessService))
            .build();

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousIdentityUsesHeaderUserId() throws Exception {
        WebConversationResponse resp = new WebConversationResponse(
                null, null, null, null,
                List.of(), 0, 20, 0L);
        when(service.list(eq("browser-user-123"), anyInt(), anyInt(), anyString()))
                .thenReturn(resp);

        mockMvc.perform(get("/api/web/conversations")
                        .header("X-Web-User-Id", "browser-user-123"))
                .andExpect(status().isOk());
    }

    @Test
    void loggedInIdentityUsesSpringSecurity() throws Exception {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("alice", "password", "ROLE_USER"));

        WebConversationResponse resp = new WebConversationResponse(
                null, null, null, null,
                List.of(), 0, 20, 0L);
        when(service.list(eq("alice"), anyInt(), anyInt(), anyString()))
                .thenReturn(resp);

        mockMvc.perform(get("/api/web/conversations")
                        .header("X-Web-User-Id", "browser-user-ignored"))
                .andExpect(status().isOk());
    }

    @Test
    void crossUserAccessReturns403() throws Exception {
        var ex = mock(com.youkeda.assistant.channel.web.WebResourceAccessException.class);
        when(ex.errorCode()).thenReturn(WebResourceAccessService.WEB_RESOURCE_FORBIDDEN);
        when(ex.getMessage()).thenReturn("无权访问该资源");
        when(service.rename(anyString(), anyLong(), anyString())).thenThrow(ex);

        mockMvc.perform(patch("/api/web/conversations/1")
                        .header("X-Web-User-Id", "attacker")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hijack\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    @Test
    void invalidPaginationPageMinusOneReturns400() throws Exception {
        mockMvc.perform(get("/api/web/conversations?page=-1")
                        .header("X-Web-User-Id", "test-user"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidPaginationSizeZeroReturns400() throws Exception {
        mockMvc.perform(get("/api/web/conversations?size=0")
                        .header("X-Web-User-Id", "test-user"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidPaginationSizeOver100Returns400() throws Exception {
        mockMvc.perform(get("/api/web/conversations?size=101")
                        .header("X-Web-User-Id", "test-user"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteIdempotentReturnsSuccess() throws Exception {
        doNothing().when(service).delete(anyString(), anyLong());

        mockMvc.perform(delete("/api/web/conversations/1")
                        .header("X-Web-User-Id", "test-user"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/web/conversations/1")
                        .header("X-Web-User-Id", "test-user"))
                .andExpect(status().isOk());
    }

    @Test
    void createConversationReturnsIdAndTitle() throws Exception {
        Instant now = Instant.now();
        WebConversationResponse resp = new WebConversationResponse(
                1L, "新会话", now, now, null, null, null, null);
        when(service.create(anyString(), anyString())).thenReturn(resp);

        mockMvc.perform(post("/api/web/conversations")
                        .header("X-Web-User-Id", "test-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"新会话\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("新会话"));
    }
}
