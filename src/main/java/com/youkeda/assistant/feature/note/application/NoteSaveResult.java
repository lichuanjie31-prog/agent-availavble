package com.youkeda.assistant.feature.note.application;

public record NoteSaveResult(boolean saved, String message, String pageUrl, int messageCount) {
}
