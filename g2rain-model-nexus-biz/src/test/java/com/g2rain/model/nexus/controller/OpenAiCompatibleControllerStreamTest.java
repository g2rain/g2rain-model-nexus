package com.g2rain.model.nexus.controller;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.ErrorKind;
import com.g2rain.common.exception.ExceptionProcessor;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.model.Result;
import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.enums.MessageRole;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.service.OpenAiCompatibleService;
import com.g2rain.model.nexus.support.OpenAiChatServerConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.async.AsyncWebRequest;
import org.springframework.web.context.request.async.StandardServletAsyncWebRequest;
import org.springframework.web.context.request.async.WebAsyncManager;
import org.springframework.web.context.request.async.WebAsyncUtils;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitterReturnValueHandler;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleController 流式")
class OpenAiCompatibleControllerStreamTest {

    private final OpenAiCompatibleController controller = new OpenAiCompatibleController();
    private final OpenAiCompatibleService service = mock(OpenAiCompatibleService.class);
    private final ExceptionProcessor exceptionProcessor = mock(ExceptionProcessor.class);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "openAiCompatibleService", service);
        ReflectionTestUtils.setField(controller, "exceptionProcessor", exceptionProcessor);
    }

    @Test
    @DisplayName("异线程出错时错误块按请求语言本地化")
    void localizesStreamErrorOnOtherThread() throws Exception {
        when(service.stream(any())).thenReturn(
            Flux.<ChatResponse>error(new BusinessException(SystemErrorCode.REMOTE_SERVICE_ERROR, "p", "boom"))
                .publishOn(Schedulers.boundedElastic())
        );
        when(exceptionProcessor.process(any(BusinessException.class), eq("zh-CN")))
            .thenReturn(Result.error(ErrorKind.UPSTREAM_FAILED, "system.50003", "localized-zh-CN"));

        PrincipalContext ctx = PrincipalContext.of();
        ctx.setAcceptLanguage("zh-CN");
        AtomicReference<Object> returned = new AtomicReference<>();
        PrincipalContextHolder.runWith(ctx, () -> {
            ChatCompletionRequest request = request();
            request.setStream(true);
            returned.set(controller.chatCompletions(request));
        });

        String body = writeSse((SseEmitter) returned.get());
        assertTrue(body.contains("localized-zh-CN"), body);
        assertFalse(body.contains(OpenAiChatServerConverter.sseDone()), body);
        verify(exceptionProcessor).process(any(BusinessException.class), eq("zh-CN"));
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

    private static String writeSse(SseEmitter emitter) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAsyncSupported(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AsyncWebRequest asyncWebRequest = new StandardServletAsyncWebRequest(request, response);
        WebAsyncManager asyncManager = WebAsyncUtils.getAsyncManager(request);
        asyncManager.setAsyncWebRequest(asyncWebRequest);

        ResponseBodyEmitterReturnValueHandler handler = new ResponseBodyEmitterReturnValueHandler(
            List.of(new StringHttpMessageConverter(StandardCharsets.UTF_8))
        );
        NativeWebRequest webRequest = new ServletWebRequest(request, response);
        handler.handleReturnValue(emitter, null, new ModelAndViewContainer(), webRequest);

        awaitContent(response, 3_000);
        if (request.isAsyncStarted()) {
            ((MockAsyncContext) request.getAsyncContext()).dispatch();
        }
        return response.getContentAsString();
    }

    private static void awaitContent(MockHttpServletResponse response, long millis) throws Exception {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            String body = response.getContentAsString();
            if (body.contains("\"error\"") || body.contains("[DONE]")) {
                Thread.sleep(50);
                return;
            }
            Thread.sleep(20);
        }
    }
}
