package com.g2rain.model.nexus.web;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * N0 第 4 项：同一接口按请求体 {@code stream} 返回 JSON VO 或 {@link SseEmitter} 时，
 * 方法声明返回类型用 {@code Object} 还是 {@code ResponseEntity<?>}，
 * Spring MVC 能否按实际返回值选对处理器。
 * <p>
 * 测试控制器仅存在于本测试包，不依赖任何外部服务。
 */
class JsonOrSseReturnTypeWebMvcTest {

    record StreamToggle(boolean stream) {
    }

    private static SseEmitter sseOnce(String data) {
        SseEmitter emitter = new SseEmitter(5_000L);
        try {
            emitter.send(SseEmitter.event().data(data));
            emitter.complete();
        }
        catch (IOException ex) {
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    @Nested
    @WebMvcTest(controllers = ObjectReturnController.class)
    @DisplayName("声明返回 Object")
    class ObjectReturnType {

        @Autowired
        private MockMvc mockMvc;

        @Test
        @DisplayName("stream=false → application/json")
        void json() throws Exception {
            mockMvc.perform(post("/n0/object")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stream\":false}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.ok").value(true));
        }

        @Test
        @DisplayName("stream=true → text/event-stream")
        void sse() throws Exception {
            MvcResult mvcResult = mockMvc.perform(post("/n0/object")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stream\":true}"))
                .andExpect(request().asyncStarted())
                .andReturn();

            mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("data: chunk-object")));
        }
    }

    @Nested
    @WebMvcTest(controllers = ResponseEntityReturnController.class)
    @DisplayName("声明返回 ResponseEntity<?>")
    class ResponseEntityReturnType {

        @Autowired
        private MockMvc mockMvc;

        @Test
        @DisplayName("stream=false → application/json")
        void json() throws Exception {
            mockMvc.perform(post("/n0/response-entity")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stream\":false}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.ok").value(true));
        }

        @Test
        @DisplayName("stream=true → text/event-stream")
        void sse() throws Exception {
            MvcResult mvcResult = mockMvc.perform(post("/n0/response-entity")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stream\":true}"))
                .andExpect(request().asyncStarted())
                .andReturn();

            mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("data: chunk-re")));
        }
    }

    @RestController
    @RequestMapping("/n0/object")
    static class ObjectReturnController {

        @PostMapping
        Object chat(@RequestBody StreamToggle body) {
            if (body.stream()) {
                return sseOnce("chunk-object");
            }
            return Map.of("ok", true);
        }
    }

    @RestController
    @RequestMapping("/n0/response-entity")
    static class ResponseEntityReturnController {

        @PostMapping
        ResponseEntity<?> chat(@RequestBody StreamToggle body) {
            if (body.stream()) {
                return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).body(sseOnce("chunk-re"));
            }
            return ResponseEntity.ok(Map.of("ok", true));
        }
    }
}
