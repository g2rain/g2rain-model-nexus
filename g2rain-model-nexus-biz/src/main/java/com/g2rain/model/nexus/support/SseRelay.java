package com.g2rain.model.nexus.support;


import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * 把 {@link Flux} 订阅到虚拟线程并写出 {@link SseEmitter}。
 * <p>
 * 超时由上游 {@code Flux.timeout} 控制，本发射器不设超时；
 * 完成、超时或客户端断开时取消订阅。流中途出错时写出错误 data 后结束，不追加结束标记。
 *
 * @author alpha
 * @since 2026/12/15
 */
public final class SseRelay {

    /**
     * 禁止实例化。
     */
    private SseRelay() {

    }

    /**
     * 订阅 {@code flux} 并写出 SSE。
     *
     * @param flux        上游流
     * @param encode      元素编码为 data 字符串
     * @param encodeError 出错时错误事件编码为 data 字符串
     * @param doneData    正常结束时追加的 data；可空表示不追加
     * @param <T>         流元素类型
     * @return 已挂好回调的 {@link SseEmitter}
     */
    public static <T> SseEmitter relay(Flux<T> flux, Function<T, String> encode, Function<Throwable, String> encodeError, @Nullable String doneData) {
        // 不设超时：首块 / 块间隔由 Flux.timeout 负责
        SseEmitter emitter = new SseEmitter();
        AtomicReference<Disposable> subscription = new AtomicReference<>();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        Runnable cancel = () -> {
            cancelled.set(true);
            Disposable disposable = subscription.getAndSet(null);
            if (Objects.nonNull(disposable) && !disposable.isDisposed()) {
                disposable.dispose();
            }
        };
        emitter.onCompletion(cancel);
        emitter.onTimeout(cancel);
        emitter.onError(_ -> cancel.run());

        Thread.startVirtualThread(() -> {
            Disposable disposable = flux.subscribe(
                item -> send(emitter, encode.apply(item), cancel),
                error -> {
                    send(emitter, encodeError.apply(error), cancel);
                    // 中途出错：写完错误块后结束，不发 [DONE]
                    completeQuietly(emitter);
                },
                () -> {
                    if (Objects.nonNull(doneData)) {
                        send(emitter, doneData, cancel);
                    }
                    completeQuietly(emitter);
                }
            );
            subscription.set(disposable);
            if (cancelled.get()) {
                disposable.dispose();
            }
        });
        return emitter;
    }

    /**
     * 写出一条 SSE data；失败则取消上游并结束发射器。
     */
    private static void send(SseEmitter emitter, String data, Runnable cancel) {
        try {
            emitter.send(SseEmitter.event().data(data, MediaType.TEXT_PLAIN));
        } catch (IOException ex) {
            cancel.run();
            emitter.completeWithError(ex);
        }
    }

    /**
     * 正常结束发射器；重复 complete 忽略。
     */
    private static void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (IllegalStateException _) {
            // 客户端已断开或已 complete
        }
    }
}
