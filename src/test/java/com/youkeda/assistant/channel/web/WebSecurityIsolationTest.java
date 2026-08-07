package com.youkeda.assistant.channel.web;

import com.youkeda.assistant.channel.web.attachment.WebAttachmentController;
import com.youkeda.assistant.channel.web.attachment.WebAttachmentResponse;
import com.youkeda.assistant.channel.web.attachment.WebAttachmentService;
import com.youkeda.assistant.channel.web.conversation.WebConversationController;
import com.youkeda.assistant.channel.web.conversation.WebConversationResponse;
import com.youkeda.assistant.channel.web.conversation.WebConversationService;
import com.youkeda.assistant.channel.web.message.WebMessageController;
import com.youkeda.assistant.channel.web.message.WebMessageResponse;
import com.youkeda.assistant.channel.web.message.WebMessageService;
import com.youkeda.assistant.channel.web.task.WebAnonymousMigrationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web 资源安全隔离测试。
 *
 * <p>验证跨用户会话、消息和附件访问均失败；
 * 匿名请求不能访问账号资源。
 */
class WebSecurityIsolationTest {

    private final WebConversationService conversationService = mock(WebConversationService.class);
    private final WebMessageService messageService = mock(WebMessageService.class);
    private final WebAttachmentService attachmentService = mock(WebAttachmentService.class);
    private final WebResourceAccessService accessService = new WebResourceAccessService();

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                    new WebConversationController(conversationService, accessService),
                    new WebMessageController(messageService),
                    new WebAttachmentController(attachmentService))
            .build();

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
        SecurityContextHolder.clearContext();
    }

    /* ---- 跨用户会话访问 ---- */

    @Test
    void crossUserConversationRenameReturns403() throws Exception {
        doThrow(new WebResourceAccessException(
                WebResourceAccessService.WEB_RESOURCE_FORBIDDEN, "无权访问该资源"))
                .when(conversationService).rename(anyString(), anyLong(), anyString());

        mockMvc.perform(patch("/api/web/conversations/1")
                        .header("X-Web-User-Id", "attacker")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"hijack\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    @Test
    void crossUserConversationDeleteReturns403() throws Exception {
        doThrow(new WebResourceAccessException(
                WebResourceAccessService.WEB_RESOURCE_FORBIDDEN, "无权访问该资源"))
                .when(conversationService).delete(anyString(), anyLong());

        mockMvc.perform(delete("/api/web/conversations/1")
                        .header("X-Web-User-Id", "attacker"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    /* ---- 跨用户消息访问 ---- */

    @Test
    void crossUserMessageHistoryReturns403() throws Exception {
        when(messageService.history(anyString(), anyLong(), any(), anyInt()))
                .thenThrow(new WebResourceAccessException(
                        WebResourceAccessService.WEB_RESOURCE_FORBIDDEN, "无权访问该资源"));

        mockMvc.perform(get("/api/web/conversations/1/messages")
                        .header("X-Web-User-Id", "attacker"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    /* ---- 跨用户附件访问 ---- */

    @Test
    void crossUserAttachmentListReturns403() throws Exception {
        when(attachmentService.list(anyString(), anyLong()))
                .thenThrow(new WebResourceAccessException(
                        WebResourceAccessService.WEB_RESOURCE_FORBIDDEN, "无权访问该资源"));

        mockMvc.perform(get("/api/web/conversations/1/attachments")
                        .header("X-Web-User-Id", "attacker"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    @Test
    void crossUserAttachmentDeleteReturns403() throws Exception {
        doThrow(new WebResourceAccessException(
                WebResourceAccessService.WEB_RESOURCE_FORBIDDEN, "无权访问该资源"))
                .when(attachmentService).delete(anyString(), anyLong(), anyLong());

        mockMvc.perform(delete("/api/web/conversations/1/attachments/1")
                        .header("X-Web-User-Id", "attacker"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("WEB_RESOURCE_FORBIDDEN"));
    }

    /* ---- 匿名请求不能访问账号资源 ---- */

    @Test
    void anonymousCannotUploadAttachment() throws Exception {
        when(attachmentService.upload(anyString(), anyLong(), any()))
                .thenThrow(new WebResourceAccessException(
                        WebResourceAccessService.WEB_AUTH_REQUIRED, "登录后可以使用文件功能"));

        mockMvc.perform(multipart("/api/web/conversations/1/attachments")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "file", "test.pdf", "application/pdf", "test content".getBytes()))
                        .header("X-Web-User-Id", "anon-user"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("WEB_AUTH_REQUIRED"));
    }

    /* ---- 登录用户身份优先于浏览器 userId ---- */

    @Test
    void loggedInUserOverridesBrowserUserId() throws Exception {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("alice", "password", "ROLE_USER"));

        WebConversationResponse resp = new WebConversationResponse(
                null, null, null, null, List.of(), 0, 20, 0L);
        when(conversationService.list("alice", 0, 20, null)).thenReturn(resp);

        // 即使 header 传了不同的 userId，也应使用 alice
        mockMvc.perform(get("/api/web/conversations")
                        .header("X-Web-User-Id", "browser-user-123"))
                .andExpect(status().isOk());
    }

    /* ---- USAGE_EXCEEDED 错误码映射 ---- */

    @Test
    void usageExceededReturns403WithErrorCode() throws Exception {
        WebChatService chatService = mock(WebChatService.class);
        WebChatHistoryService historyService = mock(WebChatHistoryService.class);
        WebAnonymousMigrationService migrationService = mock(WebAnonymousMigrationService.class);

        when(chatService.chat(any(), any()))
                .thenThrow(new WebResourceAccessException("USAGE_EXCEEDED", "匿名额度已用完"));

        MockMvc chatMvc = MockMvcBuilders.standaloneSetup(
                        new WebChatController(chatService, historyService, accessService, migrationService))
                .build();

        chatMvc.perform(post("/api/web/chat")
                        .header("X-Web-User-Id", "anon-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("USAGE_EXCEEDED"));
    }
}
