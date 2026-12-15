package com.g2rain.model.nexus.dto;

import com.g2rain.common.json.JsonCodecFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ChatCompletionRequest 反序列化与序列化")
class ChatCompletionRequestTest {

    @Test
    @DisplayName("公共字段与 stop 单值、未知字段进 extensions")
    void deserializesCommonFieldsStopSingleAndExtensions() {
        String json = """
            {
              "model": "m1",
              "messages": [{"role": "user", "content": "hi"}],
              "temperature": 0.2,
              "top_p": 0.9,
              "max_tokens": 100,
              "max_completion_tokens": 200,
              "stop": "END",
              "stream": true,
              "stream_options": {"include_usage": true},
              "chat_template_kwargs": {"enable_thinking": false},
              "foo": 1
            }
            """;

        ChatCompletionRequest request = JsonCodecFactory.instance().str2obj(json, ChatCompletionRequest.class);

        assertEquals("m1", request.getModel());
        assertEquals(0.2, request.getTemperature());
        assertEquals(0.9, request.getTopP());
        assertEquals(100, request.getMaxTokens());
        assertEquals(200, request.getMaxCompletionTokens());
        assertEquals(List.of("END"), request.getStop());
        assertEquals(Boolean.TRUE, request.getStream());
        assertEquals(Boolean.TRUE, request.getStreamOptions().get("include_usage"));
        assertInstanceOf(Map.class, request.getExtensions().get("chat_template_kwargs"));
        assertEquals(false, ((Map<?, ?>) request.getExtensions().get("chat_template_kwargs")).get("enable_thinking"));
        assertEquals(1, request.getExtensions().get("foo"));
    }

    @Test
    @DisplayName("序列化时 extensions 平铺到顶层")
    void serializesExtensionsFlattened() {
        ChatCompletionRequest request = new ChatCompletionRequest();
        request.setModel("m1");
        request.setTemperature(0.5);
        request.putExtension("foo", 1);
        request.putExtension("bar", "x");

        String json = JsonCodecFactory.instance().obj2str(request);

        assertTrue(json.contains("\"model\":\"m1\"") || json.contains("\"model\" : \"m1\""));
        assertTrue(json.contains("\"temperature\":0.5") || json.contains("\"temperature\" : 0.5"));
        assertTrue(json.contains("\"foo\":1") || json.contains("\"foo\" : 1"));
        assertTrue(json.contains("\"bar\":\"x\"") || json.contains("\"bar\" : \"x\""));
        assertTrue(!json.contains("\"extensions\""));
    }

    @Test
    @DisplayName("stop 数组仍按列表接收")
    void deserializesStopArray() {
        String json = """
            {
              "model": "m1",
              "messages": [{"role": "user", "content": "hi"}],
              "stop": ["A", "B"]
            }
            """;

        ChatCompletionRequest request = JsonCodecFactory.instance().str2obj(json, ChatCompletionRequest.class);
        assertEquals(List.of("A", "B"), request.getStop());
        assertInstanceOf(List.class, request.getStop());
    }
}
