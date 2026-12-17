package com.g2rain.model.nexus.service.impl;

import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.ModelUsageRecordDto;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.openai.OpenAiModelClient;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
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

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleServiceImpl.chat")
class OpenAiCompatibleServiceImplChatTest {

    private final OpenAiCompatibleServiceImpl service = new OpenAiCompatibleServiceImpl();
    private final ModelServiceProfileService profileService = mock(ModelServiceProfileService.class);
    private final ModelUsageRecordService usageRecordService = mock(ModelUsageRecordService.class);
    private final ModelClientRegistry registry = mock(ModelClientRegistry.class);
    private final ChatModel chatModel = mock(ChatModel.class);
    private final OpenAiModelClient openAiModelClient = new OpenAiModelClient();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceProfileService", profileService);
        ReflectionTestUtils.setField(service, "modelUsageRecordService", usageRecordService);
        ReflectionTestUtils.setField(service, "modelClientRegistry", registry);
    }

    @Test
    @DisplayName("用模拟 ChatModel 验证 options 与用量落库")
    void chatPassesOptionsAndRecordsUsage() {
        ModelEndpoint endpoint = new ModelEndpoint(
            11L, 22L, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, 1, null, 256, null, null, Map.of("from_endpoint", true)
        );
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));
        when(registry.chatModel(endpoint, false)).thenReturn(chatModel);
        when(registry.require("OPENAI")).thenReturn(openAiModelClient);

        ChatResponse chatResponse = ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage("ok"))))
            .metadata(ChatResponseMetadata.builder()
                .id("chat-1")
                .model("gpt-test")
                .usage(new DefaultUsage(3, 5))
                .build())
            .build();
        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse);

        ChatCompletionRequest request = new ChatCompletionRequest();
        request.setModel("gpt-test");
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent("hi");
        request.setMessages(List.of(message));
        request.setTemperature(0.1);
        request.putExtension("from_request", 1);

        ChatCompletionResponse response = service.chat(request);

        assertEquals("ok", response.getChoices().getFirst().getMessage().getContent());

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        OpenAiChatOptions options = assertInstanceOf(OpenAiChatOptions.class, promptCaptor.getValue().getOptions());
        assertEquals(0.1, options.getTemperature());
        assertEquals(256, options.getMaxTokens());
        assertEquals(1, options.getExtraBody().get("from_request"));
        assertEquals(true, options.getExtraBody().get("from_endpoint"));

        ArgumentCaptor<ModelUsageRecordDto> usageCaptor = ArgumentCaptor.forClass(ModelUsageRecordDto.class);
        verify(usageRecordService).save(usageCaptor.capture());
        assertEquals(11L, usageCaptor.getValue().getProfileId());
        assertEquals(22L, usageCaptor.getValue().getCatalogId());
        assertEquals(3, usageCaptor.getValue().getPromptTokens());
        assertEquals(5, usageCaptor.getValue().getCompletionTokens());
        verify(registry).chatModel(eq(endpoint), eq(false));
    }
}
