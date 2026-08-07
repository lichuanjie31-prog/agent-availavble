package com.youkeda.assistant.feature.note.port;

import com.youkeda.assistant.feature.note.domain.ConversationNote;
import com.youkeda.assistant.feature.note.domain.ConversationSlice;

import java.time.LocalDateTime;

public interface ConversationNoteSummarizer {
    ConversationNote summarize(ConversationSlice conversation, LocalDateTime savedAt);
}
