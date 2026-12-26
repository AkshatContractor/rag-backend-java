package com.rag.backend.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpMethod;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.internal.RetryUtils;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Turns text into vectors with gemini-embedding-001 on Vertex AI.
 * LangChain4j's own Gemini embedding model uses a different request format,
 * which Vertex AI does not use for this model.
 */
@RequiredArgsConstructor
class VertexEmbeddingModel implements EmbeddingModel {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_RETRIES = 1;

    private final HttpClient httpClient;
    private final String baseUrl;
    private final String modelName;

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
        // This model takes one text per request.
        return Response.from(segments.stream().map(segment -> embedOne(segment.text())).toList());
    }

    @Override
    public String modelName() {
        return modelName;
    }

    private Embedding embedOne(String text) {
        return RetryUtils.withRetryMappingExceptions(() -> {
            HttpRequest request = HttpRequest.builder()
                    .method(HttpMethod.POST)
                    .url(baseUrl + "/models/" + modelName + ":predict")
                    .addHeader("Content-Type", "application/json")
                    .body(JSON.writeValueAsString(Map.of("instances", List.of(Map.of("content", text)))))
                    .build();
            return parse(httpClient.execute(request).body());
        }, MAX_RETRIES);
    }

    private static Embedding parse(String body) throws JsonProcessingException {
        JsonNode values = JSON.readTree(body).at("/predictions/0/embeddings/values");
        if (!values.isArray() || values.isEmpty()) {
            throw new IllegalStateException("Vertex AI returned no embedding");
        }
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = values.get(i).floatValue();
        }
        return Embedding.from(vector);
    }
}
