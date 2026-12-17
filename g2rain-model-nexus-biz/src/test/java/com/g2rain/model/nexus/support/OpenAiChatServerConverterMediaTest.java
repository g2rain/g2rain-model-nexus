package com.g2rain.model.nexus.support;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.schema.ContentPart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("OpenAiChatServerConverter 媒体转换")
class OpenAiChatServerConverterMediaTest {

    @Test
    @DisplayName("图片 data URL 解析为 Media 字节与 MIME")
    void imageDataUrlToMedia() {
        byte[] bytes = "png-bytes".getBytes(StandardCharsets.UTF_8);
        String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
        ChatMessage message = userWithParts("look", ContentPart.imageUrl(dataUrl));

        Prompt prompt = OpenAiChatServerConverter.toPrompt(List.of(message));
        UserMessage user = assertInstanceOf(UserMessage.class, prompt.getInstructions().getFirst());
        assertEquals("look", user.getText());
        assertEquals(1, user.getMedia().size());
        Media media = user.getMedia().getFirst();
        assertEquals("image/png", media.getMimeType().toString());
        assertArrayEquals(bytes, media.getDataAsByteArray());
    }

    @Test
    @DisplayName("视频地址原样传给 Media")
    void videoUrlPassedAsIs() {
        String url = "https://cdn.example.com/clip.mp4";
        ChatMessage message = userWithParts("watch", ContentPart.videoUrl(url));

        Prompt prompt = OpenAiChatServerConverter.toPrompt(List.of(message));
        UserMessage user = assertInstanceOf(UserMessage.class, prompt.getInstructions().getFirst());
        Media media = user.getMedia().getFirst();
        assertEquals(url, media.getData());
    }

    @Test
    @DisplayName("非 data URL 图片报 MODEL_INPUT_UNSUPPORTED")
    void nonDataImageRejected() {
        ChatMessage message = userWithParts("x", ContentPart.imageUrl("https://example.com/a.png"));
        BusinessException ex = assertThrows(BusinessException.class,
            () -> OpenAiChatServerConverter.toPrompt(List.of(message)));
        assertEquals(NexusErrorCode.MODEL_INPUT_UNSUPPORTED.code(), ex.getErrorCode());
        assertEquals(ContentPart.TYPE_IMAGE_URL, ex.getIndexArgs()[0]);
    }

    private static ChatMessage userWithParts(String text, ContentPart... parts) {
        ChatMessage message = new ChatMessage();
        message.setRole(MessageRole.USER);
        message.setContent(text);
        message.setParts(List.of(parts));
        return message;
    }
}
