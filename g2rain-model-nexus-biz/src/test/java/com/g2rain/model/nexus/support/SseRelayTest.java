package com.g2rain.model.nexus.support;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.SystemErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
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
import reactor.core.publisher.Sinks;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SseRelay")
class SseRelayTest {

    @Test
    @DisplayName("块顺序与 [DONE]")
    void emitsChunksThenDone() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        String body = writeSse(
            Flux.just("a", "b").doOnTerminate(finished::countDown),
            s -> s,
            Throwable::getMessage,
            OpenAiChatServerConverter.sseDone(),
            finished
        );
        int indexA = Math.max(body.indexOf("data:a"), body.indexOf("data: a"));
        int indexB = Math.max(body.indexOf("data:b"), body.indexOf("data: b"));
        assertTrue(indexA >= 0 && indexB > indexA, body);
        assertTrue(body.contains("[DONE]"), body);
    }

    @Test
    @DisplayName("中途出错发错误块且不发 [DONE]")
    void emitsErrorWithoutDone() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        String body = writeSse(
            Flux.concat(
                Flux.just("ok"),
                Flux.error(new BusinessException(SystemErrorCode.REMOTE_SERVICE_ERROR, "p", "boom"))
            ).doOnTerminate(finished::countDown),
            s -> s,
            _ -> "{\"error\":{\"message\":\"boom\"}}",
            OpenAiChatServerConverter.sseDone(),
            finished
        );
        assertTrue(body.contains("ok"), body);
        assertTrue(body.contains("\"error\""), body);
        assertFalse(body.contains("[DONE]"), body);
    }

    @Test
    @DisplayName("客户端断开时取消上游订阅")
    void cancelsUpstreamOnClientDisconnect() throws Exception {
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        CountDownLatch subscribed = new CountDownLatch(1);
        CountDownLatch first = new CountDownLatch(1);
        SseEmitter emitter = SseRelay.relay(
            sink.asFlux()
                .doOnSubscribe(_ -> subscribed.countDown())
                .doOnCancel(() -> cancelled.set(true))
                .doOnNext(_ -> first.countDown()),
            s -> s,
            Throwable::getMessage,
            OpenAiChatServerConverter.sseDone()
        );

        assertTrue(subscribed.await(2, TimeUnit.SECONDS));
        sink.tryEmitNext("first");
        assertTrue(first.await(2, TimeUnit.SECONDS));

        // MockMvc 下 complete() 不一定回调 onCompletion；直接触发 SseRelay 注册的完成回调
        var field = org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.class
            .getDeclaredField("completionCallback");
        field.setAccessible(true);
        ((Runnable) field.get(emitter)).run();
        assertTrue(awaitTrue(cancelled, 2_000));
    }

    private static String writeSse(Flux<String> flux, Function<String, String> encode,
                                  Function<Throwable, String> encodeError, String done,
                                  CountDownLatch finished) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAsyncSupported(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AsyncWebRequest asyncWebRequest = new StandardServletAsyncWebRequest(request, response);
        WebAsyncManager asyncManager = WebAsyncUtils.getAsyncManager(request);
        asyncManager.setAsyncWebRequest(asyncWebRequest);

        ResponseBodyEmitterReturnValueHandler handler = new ResponseBodyEmitterReturnValueHandler(
            List.of(new StringHttpMessageConverter(StandardCharsets.UTF_8))
        );
        SseEmitter emitter = SseRelay.relay(flux, encode, encodeError, done);
        NativeWebRequest webRequest = new ServletWebRequest(request, response);
        handler.handleReturnValue(emitter, null, new ModelAndViewContainer(), webRequest);

        assertTrue(finished.await(3, TimeUnit.SECONDS), "upstream should finish");
        // 等 virtual thread 把 earlySend / complete 刷进 response
        awaitContent(response, 2_000);
        if (request.isAsyncStarted()) {
            ((MockAsyncContext) request.getAsyncContext()).dispatch();
        }
        return response.getContentAsString();
    }

    private static void awaitContent(MockHttpServletResponse response, long millis) throws Exception {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            if (!response.getContentAsString().isEmpty()) {
                Thread.sleep(50);
                return;
            }
            Thread.sleep(20);
        }
    }

    private static boolean awaitTrue(AtomicBoolean flag, long millis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline) {
            if (flag.get()) {
                return true;
            }
            Thread.sleep(20);
        }
        return flag.get();
    }
}
