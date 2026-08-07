package com.youkeda.assistant.infrastructure.persistence.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.youkeda.assistant.platform.memory.conversation.model.ConversationTurn;
import com.youkeda.assistant.infrastructure.persistence.repository.ChatMessageRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.ConversationTurnRepository;
import com.youkeda.assistant.infrastructure.persistence.repository.LongTermMemoryRepository;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AgentMemoryManagerTest {
    private final List<com.youkeda.assistant.platform.memory.conversation.model.ChatMessage> rows = new ArrayList<>();
    private final Map<String, ConversationTurn> turns = new HashMap<>();
    private final AtomicLong ids = new AtomicLong();
    private AgentMemoryManager manager;
    private ChatMessageRepository messageRepository;
    private ConversationTurnRepository turnRepository;
    private LongTermMemoryRepository memoryRepository;

    @BeforeEach
    void setUp() {
        messageRepository = mock(ChatMessageRepository.class);
        turnRepository = mock(ConversationTurnRepository.class);
        memoryRepository = mock(LongTermMemoryRepository.class);

        when(messageRepository.save(any())).thenAnswer(invocation -> {
            var row = (com.youkeda.assistant.platform.memory.conversation.model.ChatMessage) invocation.getArgument(0);
            if (row.getId() == null) { row.setId(ids.incrementAndGet()); rows.add(row); }
            return row;
        });
        when(messageRepository.findTop500ByUserIdOrderByIdDesc(any())).thenAnswer(invocation ->
                rows.stream().filter(r -> r.getUserId().equals(invocation.getArgument(0)))
                        .sorted(Comparator.comparing(com.youkeda.assistant.platform.memory.conversation.model.ChatMessage::getId).reversed())
                        .limit(500).toList());
        when(turnRepository.findTop50ByUserIdOrderBySequenceDesc(any())).thenReturn(List.of());
        when(messageRepository.findByUserIdAndExternalMessageId(any(), any())).thenAnswer(invocation ->
                rows.stream().filter(r -> Objects.equals(r.getUserId(), invocation.getArgument(0))
                                && Objects.equals(r.getExternalMessageId(), invocation.getArgument(1))).findFirst());
        when(messageRepository.findByUserIdAndTurnIdOrderByMessageSequenceAsc(any(), any())).thenAnswer(invocation ->
                rows.stream().filter(r -> r.getUserId().equals(invocation.getArgument(0))
                                && r.getTurnId().equals(invocation.getArgument(1)))
                        .sorted(Comparator.comparing(com.youkeda.assistant.platform.memory.conversation.model.ChatMessage::getMessageSequence)).toList());
        when(messageRepository.findTop20ByUserIdAndContentContainingIgnoreCaseOrderByIdDesc(any(), any()))
                .thenReturn(List.of());

        when(turnRepository.save(any())).thenAnswer(invocation -> {
            ConversationTurn turn = invocation.getArgument(0); turns.put(turn.getId(), turn); return turn;
        });
        when(turnRepository.findById(any())).thenAnswer(invocation ->
                Optional.ofNullable(turns.get(invocation.getArgument(0))));
        when(turnRepository.findTopByUserIdOrderBySequenceDesc(any())).thenAnswer(invocation ->
                turns.values().stream().filter(t -> t.getUserId().equals(invocation.getArgument(0)))
                        .max(Comparator.comparing(ConversationTurn::getSequence)));
        when(memoryRepository.findTop10ByUserIdAndActiveTrueAndExpiresAtAfterOrderByUpdatedAtDesc(any(), any()))
                .thenReturn(List.of());
        when(memoryRepository.findFirstByUserIdAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(any(), any()))
                .thenReturn(Optional.empty());

        manager = new AgentMemoryManager(messageRepository, turnRepository, memoryRepository,
                new ToolChainRepair(), new ObjectMapper(), 2, 100_000);
    }

    @Test
    void keepsCompleteLatestTurnsAndPersistsAllHistory() {
        for (long i = 1; i <= 3; i++) {
            var started = manager.startTurn("u1", i, UserMessage.from("问题" + i));
            manager.add("u1", started.turnId(), AiMessage.from("回答" + i));
            manager.completeTurn(started.turnId());
        }

        assertThat(rows).hasSize(6); // 数据库完整保留三轮
        assertThat(manager.getMessages("u1")).extracting(Object::toString)
                .allMatch(s -> !s.contains("问题1") && !s.contains("回答1"));
        assertThat(manager.getMessages("u1")).hasSize(4); // 窗口只保留最近两轮
    }

    @Test
    void repeatedExternalMessageIsIdempotent() {
        var first = manager.startTurn("u1", 99L, UserMessage.from("你好"));
        manager.add("u1", first.turnId(), AiMessage.from("你好呀"));
        manager.completeTurn(first.turnId());

        var repeated = manager.startTurn("u1", 99L, UserMessage.from("你好"));

        assertThat(repeated.duplicate()).isTrue();
        assertThat(repeated.existingAnswer()).isEqualTo("你好呀");
        assertThat(rows).hasSize(2);
        verify(messageRepository, times(2)).save(any());
    }

    @Test
    void persistsTextPartOfMultimodalUserMessage() {
        UserMessage multimodal = UserMessage.from(List.of(
                TextContent.from("请描述这张图片"),
                ImageContent.from("data:image/png;base64,AA==")));

        manager.startTurn("u1", 100L, multimodal);

        assertThat(rows).singleElement()
                .extracting(com.youkeda.assistant.platform.memory.conversation.model.ChatMessage::getContent)
                .isEqualTo("请描述这张图片");
    }

    @Test
    void removesBinaryMultimodalContentAfterTurnCompletes() {
        UserMessage multimodal = UserMessage.from(List.of(
                TextContent.from("请描述这张图片"),
                ImageContent.from("data:image/png;base64,AA==")));
        var started = manager.startTurn("u1", 101L, multimodal);

        assertThat((UserMessage) manager.getMessages("u1").get(0))
                .extracting(m -> m.contents().size()).isEqualTo(2);

        manager.completeTurn(started.turnId());

        assertThat((UserMessage) manager.getMessages("u1").get(0))
                .extracting(m -> m.contents().size()).isEqualTo(1);
    }

    @Test
    void discardsIncompleteToolCallAfterRestart() {
        var started = manager.startTurn("u1", 102L, UserMessage.from("杭州天气"));
        ToolExecutionRequest request = ToolExecutionRequest.builder()
                .id("call-1")
                .name("getWeather")
                .arguments("{\"city\":\"杭州\"}")
                .build();
        manager.add("u1", started.turnId(), AiMessage.from(request));

        AgentMemoryManager restarted = new AgentMemoryManager(
                messageRepository, turnRepository, memoryRepository,
                new ToolChainRepair(), new ObjectMapper(), 50, 100_000);

        assertThat(restarted.getMessages("u1")).noneMatch(message ->
                message instanceof AiMessage ai && ai.hasToolExecutionRequests());
    }
}
