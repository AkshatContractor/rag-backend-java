package com.rag.backend.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Asks the main model first. If Google refuses, is too busy or takes too long,
 * asks the backup model instead, so the visitor still gets an answer.
 */
@Slf4j
@RequiredArgsConstructor
class FallbackChatModel implements ChatModel {

    private final ChatModel main;
    private final ChatModel backup;

    @Override
    public ChatResponse doChat(ChatRequest request) {
        try {
            return main.chat(request);
        } catch (RuntimeException e) {
            log.warn("Main Gemini model failed, using the backup: {}", e.toString());
            return backup.chat(request);
        }
    }
}
