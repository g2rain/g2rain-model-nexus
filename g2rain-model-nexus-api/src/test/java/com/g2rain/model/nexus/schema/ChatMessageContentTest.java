package com.g2rain.model.nexus.schema;

import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.model.nexus.enums.MessageRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ChatMessage content 字符串 / 内容块")
class ChatMessageContentTest {

    @Test
    @DisplayName("字符串 content 反序列化与序列化往返")
    void stringContentRoundTrip() {
        String json = """
            {"role":"user","content":"hello"}
            """;
        ChatMessage message = JsonCodecFactory.instance().str2obj(json, ChatMessage.class);
        assertEquals(MessageRole.USER, message.getRole());
        assertEquals("hello", message.getContent());
        assertNull(message.getParts());

        String out = JsonCodecFactory.instance().obj2str(message);
        assertTrue(out.contains("\"content\":\"hello\"") || out.contains("\"content\" : \"hello\""));
        assertTrue(!out.contains("image_url"));
    }

    @Test
    @DisplayName("内容块数组：文本拼入 content，媒体进 parts；序列化文本在前")
    void arrayContentRoundTrip() {
        String json = """
            {
              "role": "user",
              "content": [
                {"type": "text", "text": "see "},
                {"type": "image_url", "image_url": {"url": "data:image/png;base64,aa"}},
                {"type": "text", "text": "this"},
                {"type": "video_url", "video_url": {"url": "https://example.com/a.mp4"}}
              ]
            }
            """;
        ChatMessage message = JsonCodecFactory.instance().str2obj(json, ChatMessage.class);
        assertEquals("see this", message.getContent());
        assertEquals(2, message.getParts().size());
        assertEquals(ContentPart.TYPE_IMAGE_URL, message.getParts().get(0).type());
        assertEquals("data:image/png;base64,aa", message.getParts().get(0).url());
        assertEquals(ContentPart.TYPE_VIDEO_URL, message.getParts().get(1).type());
        assertEquals("https://example.com/a.mp4", message.getParts().get(1).url());

        String out = JsonCodecFactory.instance().obj2str(message);
        ChatMessage again = JsonCodecFactory.instance().str2obj(out, ChatMessage.class);
        assertEquals("see this", again.getContent());
        assertEquals(2, again.getParts().size());
        assertInstanceOf(List.class, again.getContentNode());
        @SuppressWarnings("unchecked")
        List<ContentPart> nodes = (List<ContentPart>) again.getContentNode();
        assertEquals(ContentPart.TYPE_TEXT, nodes.getFirst().type());
        assertEquals("see this", nodes.getFirst().text());
    }
}
