package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.openai.OpenAiModelClient;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import com.g2rain.model.nexus.support.SupportConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleServiceImpl 能力响应头")
class OpenAiCompatibleServiceImplHeadersTest {

    private final OpenAiCompatibleServiceImpl service = new OpenAiCompatibleServiceImpl();
    private final ModelServiceProfileService profileService = mock(ModelServiceProfileService.class);
    private final ModelUsageRecordService usageRecordService = mock(ModelUsageRecordService.class);
    private final ModelClientRegistry registry = mock(ModelClientRegistry.class);
    private final ChatModel chatModel = mock(ChatModel.class);
    private final OpenAiModelClient openAiModelClient = new OpenAiModelClient();
    private final UpstreamProperties upstreamProperties = new UpstreamProperties();
    private MockHttpServletResponse httpResponse;

    @BeforeEach
    void setUp() {
        upstreamProperties.setStreamFirstTimeout(Duration.ofMillis(200));
        upstreamProperties.setStreamIdleTimeout(Duration.ofMillis(200));
        ReflectionTestUtils.setField(service, "modelServiceProfileService", profileService);
        ReflectionTestUtils.setField(service, "modelUsageRecordService", usageRecordService);
        ReflectionTestUtils.setField(service, "modelClientRegistry", registry);
        ReflectionTestUtils.setField(service, "upstreamProperties", upstreamProperties);

        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpResponse = new MockHttpServletResponse();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(httpRequest, httpResponse));

        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));
        when(registry.require("OPENAI")).thenReturn(openAiModelClient);
        when(registry.chatModel(endpoint, false)).thenReturn(chatModel);
        when(registry.chatModel(endpoint, true)).thenReturn(chatModel);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("成功响应带头")
    void successWritesHeaders() {
        when(chatModel.call(any(Prompt.class))).thenReturn(okResponse());
        service.chat(request());
        assertHeaders();
    }

    @Test
    @DisplayName("业务失败时头仍在")
    void failureKeepsHeaders() {
        when(chatModel.call(any(Prompt.class))).thenThrow(
            new BusinessException(NexusErrorCode.UPSTREAM_REJECTED, "openai", "bad")
        );
        assertThrows(BusinessException.class, () -> service.chat(request()));
        assertHeaders();
    }

    @Test
    @DisplayName("流式开流时带头")
    void streamWritesHeaders() {
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(okResponse()));
        service.stream(request()).collectList().block();
        assertHeaders();
        // 空值不写：本用例 endpoint 四项都有值，再验一个 null 场景
    }

    @Test
    @DisplayName("值为空的能力头不写")
    void omitsNullHeaders() {
        ModelEndpoint sparse = new ModelEndpoint(
            11L, 22L, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, 1, 4096, null, true, null, Map.of()
        );
        when(profileService.selectEndpoints(any())).thenReturn(List.of(sparse));
        when(registry.chatModel(eq(sparse), eq(false))).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(okResponse());

        service.chat(request());
        assertEquals("4096", httpResponse.getHeader(SupportConstants.HEADER_CONTEXT_WINDOW));
        assertNull(httpResponse.getHeader(SupportConstants.HEADER_MAX_TOKENS));
        assertEquals("true", httpResponse.getHeader(SupportConstants.HEADER_VISION));
        assertNull(httpResponse.getHeader(SupportConstants.HEADER_VIDEO));
    }

    private void assertHeaders() {
        assertEquals("gpt-test", httpResponse.getHeader(SupportConstants.HEADER_MODEL));
        assertEquals("8192", httpResponse.getHeader(SupportConstants.HEADER_CONTEXT_WINDOW));
        assertEquals("1024", httpResponse.getHeader(SupportConstants.HEADER_MAX_TOKENS));
        assertEquals("true", httpResponse.getHeader(SupportConstants.HEADER_VISION));
        assertEquals("false", httpResponse.getHeader(SupportConstants.HEADER_VIDEO));
    }

    private static ChatCompletionRequest request() {
        ChatCompletionRequest request = new ChatCompletionRequest();
        request.setModel("gpt-test");
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent("hi");
        request.setMessages(List.of(message));
        return request;
    }

    private static ModelEndpoint endpoint() {
        return new ModelEndpoint(
            11L, 22L, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, 1, 8192, 1024, true, false, Map.of()
        );
    }

    private static ChatResponse okResponse() {
        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage("ok"))))
            .metadata(ChatResponseMetadata.builder()
                .id("c1")
                .model("gpt-test")
                .usage(new DefaultUsage(1, 1))
                .build())
            .build();
    }
}
