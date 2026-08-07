package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.memory.conversation.model.LongTermMemory;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContext;
import com.youkeda.assistant.platform.tool.context.ToolExecutionContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class MemoryToolTest {
    private final MemoryService service = mock(MemoryService.class);
    private final MemoryTool tool = new MemoryTool(service, new ObjectMapper());

    @AfterEach
    void cleanup() {
        ToolExecutionContextHolder.clear();
    }

    @Test
    void userIdentityComesFromTrustedContext() {
        ToolExecutionContextHolder.set(new ToolExecutionContext("real-user", "turn-1", "call-1"));
        LongTermMemory memory = new LongTermMemory();
        memory.setId(8L);
        memory.setCategory("PREFERENCE");
        memory.setMemoryKey("favorite_poet");
        memory.setMemoryValue("李白");
        when(service.save("real-user", "turn-1", MemoryCategory.PREFERENCE,
                "favorite_poet", "李白")).thenReturn(memory);

        String result = tool.saveMemory("PREFERENCE", "favorite_poet", "李白");

        assertTrue(result.contains("\"success\":true"));
        assertTrue(result.contains("\"memoryId\":8"));
    }

    @Test
    void missingContextIsRejected() {
        String result = tool.searchMemory("我喜欢谁的诗", null, null);
        assertTrue(result.contains("\"success\":false"));
        verify(service, never()).search(anyString(), anyString(), any(), anyInt());
    }
}
