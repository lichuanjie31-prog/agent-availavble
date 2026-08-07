package com.youkeda.assistant.platform.knowledge.rag;

public interface DocumentParserPort {
    String extractText(String fileName,byte[] fileBytes);
}
