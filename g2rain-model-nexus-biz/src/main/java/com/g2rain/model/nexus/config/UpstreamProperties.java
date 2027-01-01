package com.g2rain.model.nexus.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 上游客户端超时与缓存配置（前缀 {@code g2rain.model-nexus.upstream}）。
 *
 * @author alpha
 * @since 2026/12/15
 */
@Data
@ConfigurationProperties(prefix = "g2rain.model-nexus.upstream")
public class UpstreamProperties {

    /**
     * 非流式调用总超时（SDK {@code callTimeout}）。
     */
    private Duration callTimeout = Duration.ofSeconds(300);

    /**
     * 流式首块超时（应用层 {@code Flux.timeout}）。
     */
    private Duration streamFirstTimeout = Duration.ofSeconds(60);

    /**
     * 流式块间隔超时（应用层 {@code Flux.timeout}）。
     */
    private Duration streamIdleTimeout = Duration.ofSeconds(30);

    /**
     * 语音识别总超时；用户在输入框前等结果，比普通调用短。
     */
    private Duration transcriptionTimeout = Duration.ofSeconds(60);

    /**
     * 上游客户端缓存。
     */
    private final Cache cache = new Cache();

    /**
     * 客户端缓存条数与空闲淘汰。
     */
    @Data
    public static class Cache {

        /**
         * 客户端缓存条数上限。
         */
        private long maxSize = 200;

        /**
         * 客户端空闲淘汰时间。
         */
        private Duration expireAfterAccess = Duration.ofMinutes(30);
    }
}
