package com.g2rain.model.nexus.protocol;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.protocol.anthropic.AnthropicModelClient;
import com.g2rain.model.nexus.protocol.gemini.GoogleGenAiModelClient;
import com.g2rain.model.nexus.protocol.openai.OpenAiModelClient;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.enums.MessageRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ModelClient.chatOptions")
class ModelClientChatOptionsTest {

    private final OpenAiModelClient openAi = new OpenAiModelClient();
    private final AnthropicModelClient anthropic = new AnthropicModelClient();
    private final GoogleGenAiModelClient gemini = new GoogleGenAiModelClient();

    @Test
    @DisplayName("公共字段映射；为空不设置")
    void mapsCommonFieldsAndSkipsNulls() {
        ChatCompletionRequest request = baseRequest();
        request.setTemperature(0.3);
        request.setTopP(0.8);
        request.setStop(List.of("STOP"));

        OpenAiChatOptions options = (OpenAiChatOptions) openAi.chatOptions(endpoint(null, null), request);

        assertEquals(0.3, options.getTemperature());
        assertEquals(0.8, options.getTopP());
        assertEquals(List.of("STOP"), options.getStop());
        assertNull(options.getMaxTokens());
        assertNull(options.getExtraBody());
        assertEquals(Boolean.TRUE, options.getStreamOptions().includeUsage());

        ChatCompletionRequest empty = baseRequest();
        OpenAiChatOptions blank = (OpenAiChatOptions) openAi.chatOptions(endpoint(null, null), empty);
        assertNull(blank.getTemperature());
        assertNull(blank.getTopP());
        assertNull(blank.getStop());
        assertNull(blank.getMaxTokens());
        assertEquals(Boolean.TRUE, blank.getStreamOptions().includeUsage());
    }

    @Test
    @DisplayName("max_tokens 三级取值")
    void resolvesMaxTokensInOrder() {
        ChatCompletionRequest withMax = baseRequest();
        withMax.setMaxTokens(10);
        withMax.setMaxCompletionTokens(20);
        assertEquals(10, ((OpenAiChatOptions) openAi.chatOptions(endpoint(30, null), withMax)).getMaxTokens());

        ChatCompletionRequest withCompletion = baseRequest();
        withCompletion.setMaxCompletionTokens(20);
        assertEquals(20, ((OpenAiChatOptions) openAi.chatOptions(endpoint(30, null), withCompletion)).getMaxTokens());

        ChatCompletionRequest fromEndpoint = baseRequest();
        assertEquals(30, ((OpenAiChatOptions) openAi.chatOptions(endpoint(30, null), fromEndpoint)).getMaxTokens());

        assertNull(((OpenAiChatOptions) openAi.chatOptions(endpoint(null, null), baseRequest())).getMaxTokens());

        GoogleGenAiChatOptions geminiOptions = (GoogleGenAiChatOptions) gemini.chatOptions(
            endpoint(40, null), fromEndpoint
        );
        assertEquals(40, geminiOptions.getMaxOutputTokens());
    }

    @Test
    @DisplayName("extensions 与 extraBody 合并，请求优先；OpenAI 进 extraBody")
    void mergesExtensionsRequestWinsForOpenAi() {
        ChatCompletionRequest request = baseRequest();
        request.putExtension("a", 1);
        request.putExtension("b", 2);

        Map<String, Object> extraBody = new LinkedHashMap<>();
        extraBody.put("b", 9);
        extraBody.put("c", 3);

        OpenAiChatOptions options = (OpenAiChatOptions) openAi.chatOptions(endpoint(null, extraBody), request);

        assertEquals(1, options.getExtraBody().get("a"));
        assertEquals(2, options.getExtraBody().get("b"));
        assertEquals(3, options.getExtraBody().get("c"));
    }

    @Test
    @DisplayName("Anthropic、Gemini 丢弃 extensions 并告警")
    void anthropicAndGeminiDiscardExtensionsWithWarn() {
        ChatCompletionRequest request = baseRequest();
        request.putExtension("foo", 1);
        request.putExtension("bar", 2);
        ModelEndpoint endpoint = endpoint(null, Map.of("baz", 3));

        ListAppender<ILoggingEvent> anthropicLogs = attach(AnthropicModelClient.class);
        ChatOptions anthropicOptions = anthropic.chatOptions(endpoint, request);
        assertTrue(anthropicOptions instanceof AnthropicChatOptions);
        assertTrue(hasWarnWithKeys(anthropicLogs, "foo", "bar", "baz"));

        ListAppender<ILoggingEvent> geminiLogs = attach(GoogleGenAiModelClient.class);
        ChatOptions geminiOptions = gemini.chatOptions(endpoint, request);
        assertTrue(geminiOptions instanceof GoogleGenAiChatOptions);
        assertTrue(hasWarnWithKeys(geminiLogs, "foo", "bar", "baz"));
    }

    private static ChatCompletionRequest baseRequest() {
        ChatCompletionRequest request = new ChatCompletionRequest();
        request.setModel("m1");
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent("hi");
        request.setMessages(List.of(message));
        return request;
    }

    private static ModelEndpoint endpoint(Integer maxTokens, Map<String, Object> extraBody) {
        return new ModelEndpoint(
            1L, 2L, "OPENAI", "openai", "https://example.com",
            "sk-test", "gpt-test", true, 1, null, maxTokens, null, null, extraBody
        );
    }

    private static ListAppender<ILoggingEvent> attach(Class<?> type) {
        Logger logger = (Logger) LoggerFactory.getLogger(type);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private static boolean hasWarnWithKeys(ListAppender<ILoggingEvent> appender, String... keys) {
        return appender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .anyMatch(message -> {
                for (String key : keys) {
                    if (!message.contains(key)) {
                        return false;
                    }
                }
                return true;
            });
    }
}
