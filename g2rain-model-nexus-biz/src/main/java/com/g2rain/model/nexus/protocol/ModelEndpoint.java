package com.g2rain.model.nexus.protocol;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 模型接入端点（仅服务内部流转，不出现在 Controller 返回值中）。
 * <p>
 * 携带调用上游所需的明文 {@code apiKey}；对外接口请使用 VO 的 {@code apiKeyConfigured}。
 *
 * @param profileId     配置主键
 * @param catalogId     目录主键（用量落库必填）
 * @param protocol      协议类型
 * @param provider      供应商
 * @param baseUrl       服务地址
 * @param apiKey        访问密钥
 * @param modelName     模型调用标识
 * @param defaultFlag   是否为同机构同类型的默认配置
 * @param version       目录版本号（客户端缓存键）
 * @param contextWindow 上下文窗口（配置优先，其次目录）
 * @param maxTokens     最大输出 token（配置优先，其次目录）
 * @param vision        是否支持图片输入（目录）
 * @param video         是否支持视频输入（目录）
 * @param extraBody     附加参数（目录与配置按顶层 key 合并，配置覆盖）
 */
public record ModelEndpoint(Long profileId, Long catalogId, String protocol, String provider, String baseUrl,
                            String apiKey, String modelName, boolean defaultFlag,
                            int version, @Nullable Integer contextWindow, @Nullable Integer maxTokens,
                            @Nullable Boolean vision, @Nullable Boolean video,
                            @Nullable Map<String, Object> extraBody) {
}
