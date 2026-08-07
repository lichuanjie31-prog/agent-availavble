package com.youkeda.assistant.infrastructure.persistence.memory;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Repairs persisted tool-call exchanges before they are sent to the model. */
@Component
public class ToolChainRepair {

    /**
     * Retains a tool result only when it immediately follows its requesting assistant message.
     * Incomplete tool-call exchanges are discarded as one unit.
     */
    public List<ChatMessage> repair(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return messages;
        }

        List<ChatMessage> repaired = new ArrayList<>();
        List<ChatMessage> pendingChain = new ArrayList<>();
        Set<String> pendingRequestIds = new LinkedHashSet<>();
        for (ChatMessage message : messages) {
            if (message instanceof AiMessage aiMessage && aiMessage.hasToolExecutionRequests()) {
                pendingChain.clear();
                pendingRequestIds.clear();
                pendingChain.add(message);
                aiMessage.toolExecutionRequests().forEach(request -> pendingRequestIds.add(request.id()));
                continue;
            }
            if (message instanceof ToolExecutionResultMessage toolResult) {
                if (pendingRequestIds.remove(toolResult.id())) {
                    pendingChain.add(message);
                    if (pendingRequestIds.isEmpty()) {
                        repaired.addAll(pendingChain);
                        pendingChain.clear();
                    }
                }
                continue;
            }

            pendingChain.clear();
            pendingRequestIds.clear();
            repaired.add(message);
        }
        return repaired;
    }
}
