package com.g2rain.model.nexus.protocol;


import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 各协议客户端创建 Spring AI 模型时的公共参数处理。
 * <p>
 * 统一处理 baseUrl 规范化、BigDecimal 转 Double 等，
 * 避免 OpenAI / Anthropic / Gemini 实现各自重复一套逻辑。
 * <p>
 * 供 {@code protocol.openai / anthropic / gemini} 等子包共用，禁止实例化。
 *
 * @author alpha
 * @since 2026/8/1
 */
public final class ModelProtocolSupport {

    /**
     * 禁止实例化。
     */
    private ModelProtocolSupport() {

    }

    /**
     * 规范化服务根地址：去首尾空白、去掉末尾多余 {@code /}。
     * <p>
     * 空白入参原样返回，表示「未配置自定义 baseUrl，走厂商默认域名」。
     *
     * @param url 配置中的 baseUrl
     * @return 规范化后的根地址，或原空白值
     */
    public static String normalizeBaseUrl(String url) {
        // 空/空白：不做处理，调用方可能依赖「未配置 baseUrl」表示用官方默认域名
        if (Strings.isBlank(url)) {
            return url;
        }

        // 去掉首尾空格，避免配置里误粘贴空格导致请求失败
        url = url.trim();
        // 返回干净的根地址，如 https://api.openai.com
        return !url.endsWith("/") ? url : url.replaceAll("/+$", "");
    }

    /**
     * BigDecimal 采样参数转 Double；null 表示不覆盖 SDK 默认值。
     *
     * @param value 配置表中的 temperature / topP 等
     * @return Double 或 null
     */
    public static @Nullable Double toDouble(@Nullable BigDecimal value) {
        // 库表用 BigDecimal 存小数；Spring AI options 要 Double
        // null 表示「不设置该采样参数」，由模型/SDK 默认值生效
        if (Objects.isNull(value)) {
            return null;
        }

        // 非 null：转为 double 包装类型
        return value.doubleValue();
    }

    /**
     * 解析本次 {@code max_tokens}：请求 {@code maxTokens} → {@code maxCompletionTokens} → 端点默认 → 不设置。
     *
     * @param request  本次请求
     * @param endpoint 接入端点
     * @return 最终 token 上限；都没有则为 null
     */
    public static @Nullable Integer resolveMaxTokens(ChatCompletionRequest request, ModelEndpoint endpoint) {
        if (Objects.nonNull(request.getMaxTokens())) {
            return request.getMaxTokens();
        }
        if (Objects.nonNull(request.getMaxCompletionTokens())) {
            return request.getMaxCompletionTokens();
        }
        return endpoint.maxTokens();
    }

    /**
     * 合并请求 {@code extensions} 与端点 {@code extraBody}：以请求为准，端点只补请求没有的顶层 key。
     *
     * @param request  本次请求
     * @param endpoint 接入端点
     * @return 合并后的 map（可能为空，不为 null）
     */
    public static Map<String, Object> mergeExtensions(ChatCompletionRequest request, ModelEndpoint endpoint) {
        Map<String, Object> merged = new LinkedHashMap<>();
        Map<String, Object> extensions = request.getExtensions();
        if (Objects.nonNull(extensions)) {
            merged.putAll(extensions);
        }
        Map<String, Object> extraBody = endpoint.extraBody();
        if (Objects.nonNull(extraBody)) {
            for (Map.Entry<String, Object> entry : extraBody.entrySet()) {
                if (!merged.containsKey(entry.getKey())) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return merged;
    }

    /**
     * 解析 OpenAI {@code seconds}。
     *
     * @param seconds 时长（秒）字符串；可空
     * @return 秒数；空白或非整数为 null
     */
    public static @Nullable Long parseSeconds(@Nullable String seconds) {
        if (Strings.isBlank(seconds)) {
            return null;
        }
        try {
            return Long.parseLong(seconds.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 将 OpenAI {@code size}（如 {@code 1280x720} / {@code 16:9}）转为厂商的宽高比 {@code ratio}。
     *
     * @param size 尺寸或比例；可空
     * @return 宽高比；无法识别为 null
     */
    public static @Nullable String resolveVideoRatio(@Nullable String size) {
        if (Strings.isBlank(size)) {
            return null;
        }
        String trimmed = size.trim();
        if (trimmed.contains(":")) {
            return trimmed;
        }
        int x = trimmed.toLowerCase().indexOf('x');
        if (x <= 0 || x >= trimmed.length() - 1) {
            return null;
        }
        try {
            int width = Integer.parseInt(trimmed.substring(0, x));
            int height = Integer.parseInt(trimmed.substring(x + 1));
            if (width <= 0 || height <= 0) {
                return null;
            }
            if (width == height) {
                return "1:1";
            }
            return width > height ? "16:9" : "9:16";
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 创建带 Bearer 鉴权的同步 {@link RestClient}（供无官方 SDK 的协议能力使用，如 Rerank）。
     *
     * @param baseUrl 已规范化的服务根地址
     * @param apiKey  API Key；空白则不带 Authorization
     * @param timeout 连接与读超时
     * @return RestClient
     */
    public static RestClient createBearerRestClient(String baseUrl, String apiKey, Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory)
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        if (Strings.isNotBlank(apiKey)) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }

        return builder.build();
    }
}
