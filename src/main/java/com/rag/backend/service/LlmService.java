package com.rag.backend.service;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class LlmService {

    private final ChatModel chatModel;

    public String generate(String prompt) throws Exception {

        log.info("Calling Gemini...");

        long start = System.nanoTime();
        ChatResponse response = chatModel.chat(
                UserMessage.from(prompt)
        );

        logUsage(response.modelName(), response.tokenUsage(), (System.nanoTime() - start) / 1_000_000);

        String answer = response.aiMessage().text();

        if (answer == null || answer.isBlank()) {
            throw new RuntimeException("LLM returned empty response");
        }

        return answer.trim();
    }

    private void logUsage(String model, TokenUsage usage, long millis) {
        if (usage == null || usage.inputTokenCount() == null
                || usage.outputTokenCount() == null || usage.totalTokenCount() == null) {
            log.info("Gemini took {} ms ({})", millis, model);
            return;
        }
        // Gemini counts thinking only in the total, so the remainder is thinking.
        int thinking = usage.totalTokenCount() - usage.inputTokenCount() - usage.outputTokenCount();
        log.info("Gemini took {} ms ({}, tokens: {} prompt, {} answer, {} thinking)",
                millis, model, usage.inputTokenCount(), usage.outputTokenCount(), thinking);
    }
}