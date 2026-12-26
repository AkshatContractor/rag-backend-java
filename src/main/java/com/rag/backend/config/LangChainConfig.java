package com.rag.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.googleai.GeminiThinkingConfig;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.qdrant.QdrantEmbeddingStore;
import io.qdrant.client.QdrantClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

@Configuration
@Slf4j
public class LangChainConfig {

    @Bean
    GoogleCredentials googleCredentials() throws IOException {
        return GoogleCredentials.getApplicationDefault()
                .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
    }

    @Bean
    ChatModel chatModel(
            GoogleCredentials credentials,
            @Value("${langchain4j.google-ai.project-id}") String projectId,
            @Value("${langchain4j.google-ai.location:global}") String location,
            @Value("${langchain4j.google-ai.chat-model.model-name}") String modelName,
            @Value("${langchain4j.google-ai.chat-model.fallback-model-name}") String fallbackModelName,
            // How much Gemini "thinks" before answering: minimal, low, medium or high.
            // Without this, Google uses a slower default.
            @Value("${langchain4j.google-ai.chat-model.thinking-level:low}") String thinkingLevel,
            // Per try. One try of the main model and two of the backup stay inside the website's 30s limit.
            @Value("${langchain4j.google-ai.chat-model.timeout-seconds:8}") long timeoutSeconds
    ) {
        log.info("Loading chat model {} (backup {}) with {} thinking", modelName, fallbackModelName, thinkingLevel);
        String url = vertexUrl(projectId, location);
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        return new FallbackChatModel(
                gemini(credentials, url, modelName, thinkingLevel, timeout, 0),
                gemini(credentials, url, fallbackModelName, thinkingLevel, timeout, 1));
    }

    private static ChatModel gemini(GoogleCredentials credentials, String url, String modelName,
                                    String thinkingLevel, Duration timeout, int maxRetries) {
        // No temperature: Google ignores it on current Gemini models and plans to reject it.
        return GoogleAiGeminiChatModel.builder()
                .httpClientBuilder(new VertexHttpClientBuilder(credentials))
                .baseUrl(url)
                .modelName(modelName)
                .thinkingConfig(GeminiThinkingConfig.builder()
                        .thinkingLevel(thinkingLevel)
                        .build())
                .timeout(timeout)
                .maxRetries(maxRetries)
                .build();
    }

    @Bean
    EmbeddingModel embeddingModel(
            GoogleCredentials credentials,
            @Value("${langchain4j.google-ai.project-id}") String projectId,
            @Value("${langchain4j.google-ai.location:global}") String location,
            @Value("${langchain4j.google-ai.embedding-model.model-name}") String modelName
    ) {
        log.info("Loading embedding model {}",  modelName);
        return new VertexEmbeddingModel(
                new VertexHttpClientBuilder(credentials)
                        .connectTimeout(Duration.ofSeconds(5))
                        .readTimeout(Duration.ofSeconds(5))
                        .build(),
                vertexUrl(projectId, location),
                modelName);
    }

    private static String vertexUrl(String projectId, String location) {
        String host = "global".equals(location) ? "aiplatform.googleapis.com" : location + "-aiplatform.googleapis.com";
        return "https://%s/v1/projects/%s/locations/%s/publishers/google".formatted(host, projectId, location);
    }

    @Bean
    public EmbeddingStore<TextSegment> embeddingStore(
            QdrantClient qdrantClient,
            @Value("${qdrant.collection-name}") String collectionName
    ) {
        log.info("Initializing Qdrant store with collection: {}", collectionName);
        return QdrantEmbeddingStore.builder()
                .client(qdrantClient)
                .collectionName(collectionName)
                .payloadTextKey("text")
                .build();
    }
}