package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.ModelServiceProfileSelectDto;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.enums.ModelCapability;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.openai.OpenAiModelClient;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.schema.ContentPart;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import com.g2rain.model.nexus.support.SupportConstants;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleServiceImpl 能力选模与输入校验")
class OpenAiCompatibleServiceImplRequireTest {

    private final OpenAiCompatibleServiceImpl service = new OpenAiCompatibleServiceImpl();
    private final ModelServiceProfileService profileService = mock(ModelServiceProfileService.class);
    private final ModelUsageRecordService usageRecordService = mock(ModelUsageRecordService.class);
    private final ModelClientRegistry registry = mock(ModelClientRegistry.class);
    private final ChatModel chatModel = mock(ChatModel.class);
    private final OpenAiModelClient openAiModelClient = new OpenAiModelClient();
    private MockHttpServletRequest httpRequest;
    private MockHttpServletResponse httpResponse;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceProfileService", profileService);
        ReflectionTestUtils.setField(service, "modelUsageRecordService", usageRecordService);
        ReflectionTestUtils.setField(service, "modelClientRegistry", registry);
        httpRequest = new MockHttpServletRequest();
        httpResponse = new MockHttpServletResponse();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(httpRequest, httpResponse));
        when(chatModel.call(any(Prompt.class))).thenReturn(okResponse());
        when(registry.require("OPENAI")).thenReturn(openAiModelClient);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("指定 model 且满足能力时用之")
    void usesNamedModelWhenCapable() {
        httpRequest.addHeader(SupportConstants.HEADER_REQUIRE, ModelCapability.VISION.code());
        ModelEndpoint named = endpoint("vision-model", false, true, false);
        ModelEndpoint other = endpoint("other", true, true, false);
        when(profileService.selectEndpoints(any())).thenReturn(List.of(other, named));
        when(registry.chatModel(named, false)).thenReturn(chatModel);

        service.chat(request("vision-model", textMessage()));
        verify(registry).chatModel(named, false);
    }

    @Test
    @DisplayName("指定 model 不满足时回落默认优先")
    void fallsBackToDefaultWhenNamedLacksCapability() {
        httpRequest.addHeader(SupportConstants.HEADER_REQUIRE, ModelCapability.VISION.code());
        ModelEndpoint named = endpoint("text-only", false, false, false);
        ModelEndpoint def = endpoint("vision-default", true, true, false);
        ModelEndpoint other = endpoint("vision-other", false, true, false);
        when(profileService.selectEndpoints(any())).thenReturn(List.of(named, other, def));
        when(registry.chatModel(def, false)).thenReturn(chatModel);

        service.chat(request("text-only", textMessage()));
        verify(registry).chatModel(def, false);
    }

    @Test
    @DisplayName("无可用能力模型时报 MODEL_CAPABILITY_MISSING")
    void missingCapability() {
        httpRequest.addHeader(SupportConstants.HEADER_REQUIRE, ModelCapability.VIDEO.code());
        when(profileService.selectEndpoints(any())).thenReturn(List.of(
            endpoint("a", true, true, false)
        ));

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.chat(request(null, textMessage())));
        assertEquals(NexusErrorCode.MODEL_CAPABILITY_MISSING.code(), ex.getErrorCode());
        assertEquals(ModelCapability.VIDEO.code(), ex.getIndexArgs()[0]);
    }

    @Test
    @DisplayName("未声明能力且含图片而模型不支持时报 MODEL_INPUT_UNSUPPORTED，且带头")
    void inputUnsupportedWithoutRequire() {
        when(profileService.selectEndpoints(any())).thenReturn(List.of(
            endpoint("text", true, false, false)
        ));
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent("see");
        message.setParts(List.of(ContentPart.imageUrl("data:image/png;base64,aa")));

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.chat(request("text", message)));
        assertEquals(NexusErrorCode.MODEL_INPUT_UNSUPPORTED.code(), ex.getErrorCode());
        assertEquals(ContentPart.TYPE_IMAGE_URL, ex.getIndexArgs()[0]);
        assertEquals("false", httpResponse.getHeader(SupportConstants.HEADER_VISION));
    }

    @Test
    @DisplayName("有能力声明时不按 modelName 过滤查询")
    void requireQueriesAllActiveLlms() {
        httpRequest.addHeader(SupportConstants.HEADER_REQUIRE, ModelCapability.VISION.code());
        ModelEndpoint vision = endpoint("v1", true, true, false);
        when(profileService.selectEndpoints(any())).thenReturn(List.of(vision));
        when(registry.chatModel(vision, false)).thenReturn(chatModel);

        service.chat(request("missing-name", textMessage()));

        ArgumentCaptor<ModelServiceProfileSelectDto> captor = ArgumentCaptor.forClass(ModelServiceProfileSelectDto.class);
        verify(profileService).selectEndpoints(captor.capture());
        assertEquals(null, captor.getValue().getModelName());
    }

    private static ChatCompletionRequest request(String model, ChatMessage message) {
        ChatCompletionRequest request = new ChatCompletionRequest();
        request.setModel(model);
        request.setMessages(List.of(message));
        return request;
    }

    private static ChatMessage textMessage() {
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent("hi");
        return message;
    }

    private static ModelEndpoint endpoint(String name, boolean defaultFlag, boolean vision, boolean video) {
        return new ModelEndpoint(
            1L, 2L, "OPENAI", "openai", "https://example.com",
            "sk", name, defaultFlag, 1, 8192, 1024, vision, video, Map.of()
        );
    }

    private static ChatResponse okResponse() {
        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage("ok"))))
            .metadata(ChatResponseMetadata.builder()
                .id("c1")
                .model("m")
                .usage(new DefaultUsage(1, 1))
                .build())
            .build();
    }
}
