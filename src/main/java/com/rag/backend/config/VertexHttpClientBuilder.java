package com.rag.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParser;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Signs every request with the Google login the app runs under, instead of an API key.
 * On Cloud Run that is the service's own account; on a PC it is
 * "gcloud auth application-default login".
 */
@RequiredArgsConstructor
class VertexHttpClientBuilder implements HttpClientBuilder {

    private final GoogleCredentials credentials;
    private final HttpClientBuilder delegate = HttpClientBuilderLoader.loadHttpClientBuilder();

    @Override
    public Duration connectTimeout() {
        return delegate.connectTimeout();
    }

    @Override
    public HttpClientBuilder connectTimeout(Duration timeout) {
        delegate.connectTimeout(timeout);
        return this;
    }

    @Override
    public Duration readTimeout() {
        return delegate.readTimeout();
    }

    @Override
    public HttpClientBuilder readTimeout(Duration timeout) {
        delegate.readTimeout(timeout);
        return this;
    }

    @Override
    public HttpClient build() {
        HttpClient client = delegate.build();
        return new HttpClient() {
            @Override
            public SuccessfulHttpResponse execute(HttpRequest request) {
                return client.execute(signed(request));
            }

            @Override
            public void execute(HttpRequest request, ServerSentEventParser parser, ServerSentEventListener listener) {
                client.execute(signed(request), parser, listener);
            }
        };
    }

    private HttpRequest signed(HttpRequest request) {
        try {
            Map<String, List<String>> headers = new HashMap<>(request.headers());
            // Returns a cached token and only fetches a new one when it is about to expire.
            headers.putAll(credentials.getRequestMetadata(URI.create(request.url())));
            return HttpRequest.builder()
                    .method(request.method())
                    .url(request.url())
                    .headers(headers)
                    .body(request.body())
                    .build();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not get a Google login token", e);
        }
    }
}
