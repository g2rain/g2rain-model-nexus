package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.ModelUsageRecordDto;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.UpstreamException;
import com.g2rain.model.nexus.protocol.openai.OpenAiModelClient;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleServiceImpl.stream")
class OpenAiCompatibleServiceImplStreamTest {

    private final OpenAiCompatibleServiceImpl service = new OpenAiCompatibleServiceImpl();
    private final ModelServiceProfileService profileService = mock(ModelServiceProfileService.class);
    private final ModelUsageRecordService usageRecordService = mock(ModelUsageRecordService.class);
    private final ModelClientRegistry registry = mock(ModelClientRegistry.class);
    private final ChatModel chatModel = mock(ChatModel.class);
    private final OpenAiModelClient openAiModelClient = new OpenAiModelClient();
    private final UpstreamProperties upstreamProperties = new UpstreamProperties();

    @BeforeEach
    void setUp() {
        upstreamProperties.setStreamFirstTimeout(Duration.ofMillis(200));
        upstreamProperties.setStreamIdleTimeout(Duration.ofMillis(200));
        ReflectionTestUtils.setField(service, "modelServiceProfileService", profileService);
        ReflectionTestUtils.setField(service, "modelUsageRecordService", usageRecordService);
        ReflectionTestUtils.setField(service, "modelClientRegistry", registry);
        ReflectionTestUtils.setField(service, "upstreamProperties", upstreamProperties);
    }

    @Test
    @DisplayName("完成后用量落库一次；上游开 streamUsage；异线程仍带 organId")
    void recordsUsageOnceOnComplete() {
        stubEndpoint();
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(
            chunk("a", null),
            chunk("b", new DefaultUsage(2, 3))
        ).publishOn(Schedulers.boundedElastic()));

        PrincipalContext ctx = PrincipalContext.of();
        ctx.setOrganId(10001L);
        List<ChatResponse> responses;
        try {
            responses = PrincipalContextHolder.callWith(ctx,
                () -> service.stream(request()).collectList().block());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertEquals(2, responses.size());

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        OpenAiChatOptions options = assertInstanceOf(OpenAiChatOptions.class, promptCaptor.getValue().getOptions());
        assertEquals(Boolean.TRUE, options.getStreamOptions().includeUsage());

        ArgumentCaptor<ModelUsageRecordDto> usageCaptor = ArgumentCaptor.forClass(ModelUsageRecordDto.class);
        verify(usageRecordService, timeout(1000)).save(usageCaptor.capture());
        assertEquals(2, usageCaptor.getValue().getPromptTokens());
        assertEquals(3, usageCaptor.getValue().getCompletionTokens());
        assertEquals(10001L, usageCaptor.getValue().getOrganId());
        verify(registry).chatModel(any(ModelEndpoint.class), eq(true));
    }

    @Test
    @DisplayName("取消时不落库")
    void doesNotRecordUsageOnCancel() {
        stubEndpoint();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
            Flux.interval(Duration.ofMillis(50)).map(i -> chunk("x", null)).take(20)
        );

        List<ChatResponse> responses = service.stream(request()).take(1).collectList().block();
        assertEquals(1, responses.size());
        verify(usageRecordService, never()).save(any());
    }

    @Test
    @DisplayName("首块超时转 UPSTREAM_TIMEOUT")
    void firstTimeoutMapsToUpstreamTimeout() {
        stubEndpoint();
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.never());

        UpstreamException upstream = assertThrows(UpstreamException.class,
            () -> service.stream(request()).blockLast());
        assertEquals(NexusErrorCode.UPSTREAM_TIMEOUT.code(), upstream.getErrorCode());
        verify(usageRecordService, never()).save(any());
    }

    @Test
    @DisplayName("块间隔超时转 UPSTREAM_TIMEOUT")
    void idleTimeoutMapsToUpstreamTimeout() {
        stubEndpoint();
        when(chatModel.stream(any(Prompt.class))).thenReturn(
            Flux.concat(Flux.just(chunk("hi", null)), Flux.never())
        );

        UpstreamException upstream = assertThrows(UpstreamException.class,
            () -> service.stream(request()).blockLast());
        assertEquals(NexusErrorCode.UPSTREAM_TIMEOUT.code(), upstream.getErrorCode());
        verify(usageRecordService, never()).save(any());
    }

    private void stubEndpoint() {
        ModelEndpoint endpoint = new ModelEndpoint(
            11L, 22L, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, 1, null, null, null, null, Map.of()
        );
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));
        when(registry.chatModel(endpoint, true)).thenReturn(chatModel);
        when(registry.require("OPENAI")).thenReturn(openAiModelClient);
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

    private static ChatResponse chunk(String text, DefaultUsage usage) {
        ChatResponseMetadata.Builder metadata = ChatResponseMetadata.builder().id("c1").model("gpt-test");
        if (usage != null) {
            metadata.usage(usage);
        }
        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage(text))))
            .metadata(metadata.build())
            .build();
    }
}
