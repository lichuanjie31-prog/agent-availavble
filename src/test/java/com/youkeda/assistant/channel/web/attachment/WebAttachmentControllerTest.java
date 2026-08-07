package com.youkeda.assistant.channel.web.attachment;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebAttachmentControllerTest {

    @Test
    void listsAttachmentMetadataForCurrentBrowserOwner() throws Exception {
        WebAttachmentService service = mock(WebAttachmentService.class);
        when(service.list("browser-1", 7L)).thenReturn(List.of(
                new WebAttachmentResponse(41L, "brief.md", "text/markdown",
                        128L, "READY", null, Instant.parse("2026-08-03T10:00:00Z"))));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                new WebAttachmentController(service)).build();

        mvc.perform(get("/api/web/conversations/7/attachments")
                        .header("X-Web-User-Id", "browser-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(41))
                .andExpect(jsonPath("$[0].fileName").value("brief.md"))
                .andExpect(jsonPath("$[0].status").value("READY"));

        verify(service).list("browser-1", 7L);
    }
}
