package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import com.youkeda.assistant.platform.memory.conversation.model.LongTermMemory;
import com.youkeda.assistant.infrastructure.persistence.repository.LongTermMemoryRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MemoryServiceTest {
    private final LongTermMemoryRepository repository = mock(LongTermMemoryRepository.class);
    private final MemoryService service = new MemoryService(repository);

    @Test
    void savesGenericPreferenceWithoutPoetSpecificCode() {
        when(repository.findFirstByUserIdAndCategoryAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(
                "u1", "PREFERENCE", "favorite_poet")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(i -> {
            LongTermMemory memory = i.getArgument(0);
            memory.setId(1L);
            return memory;
        });

        LongTermMemory result = service.save("u1", "turn1", MemoryCategory.PREFERENCE,
                "favorite_poet", "李白");

        assertEquals("PREFERENCE", result.getCategory());
        assertEquals("favorite_poet", result.getMemoryKey());
        assertEquals("李白", result.getMemoryValue());
    }

    @Test
    void updatesExistingMemoryInsteadOfAddingConflict() {
        LongTermMemory existing = memory(5L, "u1", "favorite_poet", "李白");
        existing.setCategory("PREFERENCE");
        when(repository.findFirstByUserIdAndCategoryAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(
                "u1", "PREFERENCE", "favorite_poet")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        LongTermMemory result = service.save("u1", "turn2", MemoryCategory.PREFERENCE,
                "favorite_poet", "杜甫");

        assertEquals(5L, result.getId());
        assertEquals("杜甫", result.getMemoryValue());
    }

    @Test
    void findsPoetPreferenceForNaturalLanguageQuestion() {
        LongTermMemory poet = memory(1L, "u1", "favorite_poet", "李白");
        poet.setCategory("PREFERENCE");
        when(repository.findActiveForUser(eq("u1"), any(LocalDateTime.class), any()))
                .thenReturn(List.of(poet));

        List<LongTermMemory> result = service.search("u1", "我喜欢谁的诗", null, 5);

        assertEquals(List.of(poet), result);
        verify(repository).saveAll(List.of(poet));
    }

    @Test
    void blocksSensitiveMemory() {
        assertThrows(IllegalArgumentException.class, () -> service.save(
                "u1", "t1", MemoryCategory.PROFILE, "api_token", "abc"));
        verify(repository, never()).save(any());
    }

    @Test
    void cannotDeleteAnotherUsersMemory() {
        LongTermMemory memory = memory(1L, "owner", "city", "杭州");
        when(repository.findById(1L)).thenReturn(Optional.of(memory));

        assertFalse(service.delete("attacker", 1L));
        assertTrue(memory.getActive());
    }

    private LongTermMemory memory(long id, String userId, String key, String value) {
        LongTermMemory memory = new LongTermMemory();
        memory.setId(id);
        memory.setUserId(userId);
        memory.setMemoryKey(key);
        memory.setMemoryValue(value);
        memory.setActive(true);
        memory.setUpdatedAt(LocalDateTime.now());
        return memory;
    }
}
