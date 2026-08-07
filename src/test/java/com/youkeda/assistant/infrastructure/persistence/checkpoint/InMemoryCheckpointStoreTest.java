package com.youkeda.assistant.infrastructure.persistence.checkpoint;

import com.youkeda.assistant.platform.agent.checkpoint.AgentCheckpoint;
import com.youkeda.assistant.platform.agent.model.AgentRequest;
import com.youkeda.assistant.platform.agent.model.RunContext;
import com.youkeda.assistant.platform.agent.runtime.AgentDefinition;
import com.youkeda.assistant.platform.agent.runtime.AgentState;
import com.youkeda.assistant.platform.agent.runtime.PendingAction;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryCheckpointStoreTest {
    @Test
    void expiredCheckpointCannotBeLoaded() {
        MutableClock clock = new MutableClock();
        InMemoryCheckpointStore store = new InMemoryCheckpointStore(clock);
        AgentDefinition definition = new AgentDefinition("agent",
                AgentDefinition.ExecutionKind.AGENT, "", 4, Duration.ofSeconds(30),
                Set.of(), Set.of(), AgentDefinition.CheckpointPolicy.ON_PENDING);
        RunContext context = new RunContext("run", "conversation", clock.instant(), Map.of());
        AgentRequest request = new AgentRequest("request", "conversation", "user",
                new AgentRequest.TextContent("hello"), Map.of(), context);
        PendingAction pending = new PendingAction.MissingInformation("more", Set.of());
        store.save(new AgentCheckpoint("checkpoint", definition, request,
                AgentState.initial(definition, request), pending, clock.instant(),
                clock.instant().plusSeconds(30)));
        clock.advance(Duration.ofSeconds(31));
        assertTrue(store.find("checkpoint").isEmpty());
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-07-30T00:00:00Z");
        void advance(Duration duration) { now = now.plus(duration); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
