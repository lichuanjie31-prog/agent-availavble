package com.youkeda.assistant.infrastructure.persistence.checkpoint;

import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.checkpoint.CheckpointStore;
import com.youkeda.assistant.platform.agent.model.AgentResult;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** 兼容期短期检查点实现，原子 claim 防止重复确认。 */
@Component
public final class InMemoryCheckpointStore implements CheckpointStore {
    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryCheckpointStore() {
        this(Clock.systemUTC());
    }

    InMemoryCheckpointStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void save(AgentCheckpoint checkpoint) {
        entries.put(checkpoint.checkpointId(), new Entry(checkpoint));
        removeExpired();
    }

    @Override
    public Optional<AgentCheckpoint> find(String checkpointId) {
        Entry entry = validEntry(checkpointId);
        return entry == null ? Optional.empty() : Optional.of(entry.checkpoint);
    }

    @Override
    public Optional<AgentCheckpoint> findPending(String userId, String conversationId) {
        removeExpired();
        return entries.values().stream()
                .filter(entry -> entry.result == null)
                .filter(entry -> !entry.claimed)
                .map(entry -> entry.checkpoint)
                .filter(checkpoint -> checkpoint.request().userId().equals(userId))
                .filter(checkpoint -> checkpoint.request().conversationId().equals(conversationId))
                .max(java.util.Comparator.comparing(AgentCheckpoint::createdAt));
    }

    @Override
    public Claim claim(String checkpointId, String commandId) {
        Entry entry = validEntry(checkpointId);
        if (entry == null) return new Claim(ClaimStatus.MISSING_OR_EXPIRED, null, null);
        synchronized (entry) {
            if (commandId.equals(entry.commandId) && entry.result != null) {
                return new Claim(ClaimStatus.DUPLICATE, entry.checkpoint, entry.result);
            }
            if (entry.claimed) return new Claim(ClaimStatus.BUSY, entry.checkpoint, null);
            entry.claimed = true;
            entry.commandId = commandId;
            return new Claim(ClaimStatus.CLAIMED, entry.checkpoint, null);
        }
    }

    @Override
    public void complete(String checkpointId, String commandId, AgentResult result) {
        Entry entry = entries.get(checkpointId);
        if (entry == null) return;
        synchronized (entry) {
            if (commandId.equals(entry.commandId)) {
                entry.result = result;
                entry.claimed = false;
            }
        }
    }

    private Entry validEntry(String checkpointId) {
        Entry entry = entries.get(checkpointId);
        if (entry != null && !clock.instant().isBefore(entry.checkpoint.expiresAt())) {
            entries.remove(checkpointId, entry);
            return null;
        }
        return entry;
    }

    private void removeExpired() {
        entries.entrySet().removeIf(item ->
                !clock.instant().isBefore(item.getValue().checkpoint.expiresAt()));
    }

    private static final class Entry {
        private final AgentCheckpoint checkpoint;
        private boolean claimed;
        private String commandId;
        private AgentResult result;
        private Entry(AgentCheckpoint checkpoint) { this.checkpoint = checkpoint; }
    }
}
