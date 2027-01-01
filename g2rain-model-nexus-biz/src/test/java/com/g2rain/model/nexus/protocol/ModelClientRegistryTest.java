package com.g2rain.model.nexus.protocol;

import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.enums.ModelProtocol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("ModelClientRegistry 客户端缓存")
class ModelClientRegistryTest {

    private ModelClient modelClient;
    private UpstreamProperties properties;
    private ModelClientRegistry registry;
    private AtomicInteger releases;

    @BeforeEach
    void setUp() {
        modelClient = mock(ModelClient.class);
        when(modelClient.protocol()).thenReturn(ModelProtocol.OPENAI);

        properties = new UpstreamProperties();
        properties.getCache().setMaxSize(200);
        properties.getCache().setExpireAfterAccess(Duration.ofMinutes(30));
        properties.setCallTimeout(Duration.ofSeconds(300));

        releases = new AtomicInteger();
        when(modelClient.createChatModel(any(), any())).thenAnswer(invocation -> {
            ChatModel chatModel = mock(ChatModel.class);
            return new ClientHandle<>(chatModel, releases::incrementAndGet);
        });

        registry = new ModelClientRegistry(List.of(modelClient), List.of(), List.of(), List.of(), properties);
    }

    @Test
    @DisplayName("同一 catalogId + version 取到同一实例")
    void sameCatalogAndVersionReturnsSameInstance() {
        ModelEndpoint endpoint = endpoint(10L, 1);
        ChatModel first = registry.chatModel(endpoint, false);
        ChatModel second = registry.chatModel(endpoint, false);

        assertSame(first, second);
        verify(modelClient, times(1)).createChatModel(any(), eq(Duration.ofSeconds(300)));
    }

    @Test
    @DisplayName("流式与非流式是两个实例")
    void streamingAndNonStreamingAreSeparate() {
        ModelEndpoint endpoint = endpoint(10L, 1);
        ChatModel nonStreaming = registry.chatModel(endpoint, false);
        ChatModel streaming = registry.chatModel(endpoint, true);

        assertNotSame(nonStreaming, streaming);
        verify(modelClient).createChatModel(any(), eq(Duration.ofSeconds(300)));
        verify(modelClient).createChatModel(any(), eq(Duration.ZERO));
    }

    @Test
    @DisplayName("version 变化得到新实例")
    void versionChangeCreatesNewInstance() {
        ChatModel v1 = registry.chatModel(endpoint(10L, 1), false);
        ChatModel v2 = registry.chatModel(endpoint(10L, 2), false);

        assertNotSame(v1, v2);
        verify(modelClient, times(2)).createChatModel(any(), eq(Duration.ofSeconds(300)));
    }

    @Test
    @DisplayName("淘汰时调用 release")
    void evictionCallsRelease() {
        properties.getCache().setMaxSize(1);
        registry = new ModelClientRegistry(List.of(modelClient), List.of(), List.of(), List.of(), properties);

        registry.chatModel(endpoint(1L, 1), false);
        registry.chatModel(endpoint(2L, 1), false);
        registry.cleanUp();

        assertTrue(releases.get() >= 1);
    }

    @Test
    @DisplayName("release 抛异常不影响主流程")
    void releaseExceptionDoesNotAffectCaller() {
        when(modelClient.createChatModel(any(), any())).thenAnswer(invocation -> {
            ChatModel chatModel = mock(ChatModel.class);
            return new ClientHandle<>(chatModel, () -> {
                throw new IllegalStateException("close failed");
            });
        });
        properties.getCache().setMaxSize(1);
        registry = new ModelClientRegistry(List.of(modelClient), List.of(), List.of(), List.of(), properties);

        registry.chatModel(endpoint(1L, 1), false);
        assertDoesNotThrow(() -> {
            registry.chatModel(endpoint(2L, 1), false);
            registry.cleanUp();
            registry.chatModel(endpoint(3L, 1), false);
        });
    }

    private static ModelEndpoint endpoint(long catalogId, int version) {
        return new ModelEndpoint(
            1L, catalogId, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, version, null, null, null, null, null
        );
    }
}
