package com.g2rain.model.nexus.support;

import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.schema.ChatCompletionChoice;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("OpenAiChatServerConverter.toChunk")
class OpenAiChatServerConverterChunkTest {

    @Test
    @DisplayName("首块带 role；正文进 delta.content；finish_reason 透传")
    void firstChunkSetsRoleAndContent() {
        ChatResponse response = ChatResponse.builder()
            .generations(List.of(new Generation(
                new AssistantMessage("hi"),
                ChatGenerationMetadata.builder().finishReason("stop").build()
            )))
            .metadata(ChatResponseMetadata.builder().id("id-1").model("m").build())
            .build();

        ChatCompletionResponse chunk = OpenAiChatServerConverter.toChunk(response, "fallback", true);
        assertEquals("chat.completion.chunk", chunk.getObject());
        ChatCompletionChoice choice = chunk.getChoices().getFirst();
        assertEquals(MessageRole.ASSISTANT, choice.getDelta().getRole());
        assertEquals("hi", choice.getDelta().getContent());
        assertEquals("stop", choice.getFinishReason());
        assertNull(choice.getMessage());
        assertNull(chunk.getUsage());
    }

    @Test
    @DisplayName("include_usage：末块空 choices + usage；关闭时过滤")
    void includeUsageControlsUsageChunk() {
        ChatResponse usageOnly = ChatResponse.builder()
            .generations(List.of())
            .metadata(ChatResponseMetadata.builder()
                .id("id-2")
                .model("m")
                .usage(new DefaultUsage(1, 2))
                .build())
            .build();
        assertTrue(OpenAiChatServerConverter.usageOnlyChunk(usageOnly));

        ChatCompletionResponse chunk = OpenAiChatServerConverter.toChunk(usageOnly, "m", false);
        assertTrue(chunk.getChoices().isEmpty());
        assertEquals(1, chunk.getUsage().getPromptTokens());
        assertEquals(2, chunk.getUsage().getCompletionTokens());

        assertTrue(OpenAiChatServerConverter.includeUsage(Map.of("include_usage", true)));
        assertFalse(OpenAiChatServerConverter.includeUsage(Map.of("include_usage", false)));
        assertFalse(OpenAiChatServerConverter.includeUsage(null));

        AtomicBoolean first = new AtomicBoolean(true);
        List<ChatResponse> source = List.of(
            ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage("x"))))
                .metadata(ChatResponseMetadata.builder().id("c").model("m").build())
                .build(),
            usageOnly
        );
        List<ChatCompletionResponse> withoutUsage = source.stream()
            .filter(r -> !OpenAiChatServerConverter.usageOnlyChunk(r))
            .map(r -> OpenAiChatServerConverter.toChunk(r, "m", first.getAndSet(false)))
            .toList();
        assertEquals(1, withoutUsage.size());
        assertNull(withoutUsage.getFirst().getUsage());
    }

    @Test
    @DisplayName("tool_calls 带 index")
    void toolCallsCarryIndex() {
        AssistantMessage.ToolCall toolCall = new AssistantMessage.ToolCall(
            "call_1", "function", "lookup", "{\"q\":1}"
        );
        ChatResponse response = ChatResponse.builder()
            .generations(List.of(new Generation(
                AssistantMessage.builder().toolCalls(List.of(toolCall)).build()
            )))
            .metadata(ChatResponseMetadata.builder().id("id-3").model("m").build())
            .build();

        ChatCompletionResponse chunk = OpenAiChatServerConverter.toChunk(response, "m", false);
        assertEquals(0, chunk.getChoices().getFirst().getDelta().getToolCalls().getFirst().getIndex());
        assertEquals("lookup", chunk.getChoices().getFirst().getDelta().getToolCalls().getFirst().getFunction().getName());
        assertNull(chunk.getChoices().getFirst().getDelta().getRole());
    }
}
