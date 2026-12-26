package com.g2rain.model.nexus.protocol;

import com.anthropic.errors.AnthropicServiceException;
import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.protocol.OpenAiErrorBody;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.openai.UpstreamTrace;
import com.google.genai.errors.ApiException;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIServiceException;
import com.volcengine.ark.runtime.exception.ArkHttpException;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * 上游模型厂商返回的错误：按上游状态码与厂商错误码归入 nexus 错误码，厂商错误码另存，
 * 由 OpenAI 错误渲染器透传给调用方。
 *
 * <p>例：OpenAI 返回 400、code=context_length_exceeded → {@code UPSTREAM_CONTEXT_OVERFLOW}，
 * {@link #getUpstreamCode()} 为 {@code context_length_exceeded}。</p>
 *
 * <p>由 {@link #of(Throwable, String)} 沿异常链识别 OpenAI / Anthropic / Gemini / 方舟 SDK、
 * RestClient（Rerank）、上游响应体不合规与超时异常；识别不了的仍按平台 {@code REMOTE_SERVICE_ERROR} 处理。</p>
 */
@Getter
public class UpstreamException extends BusinessException {

    /**
     * 额度不足的厂商码：OpenAI {@code insufficient_quota}、Anthropic {@code billing_error}。
     */
    private static final Set<String> QUOTA_CODES = Set.of("insufficient_quota", "billing_error");

    /**
     * 上下文过长的厂商码：OpenAI {@code context_length_exceeded}。
     */
    private static final Set<String> CONTEXT_CODES = Set.of("context_length_exceeded");

    /**
     * 内容安全拦截的厂商码后缀：千帆 {@code video_generation_prompt_unsafe} 等，随 403 返回，但与密钥无关。
     */
    private static final String UNSAFE_CODE_SUFFIX = "_unsafe";

    /**
     * 原文最大长度。
     */
    private static final int MESSAGE_MAX = 500;

    /**
     * 密钥脱敏：sk- 开头的 key 与 Bearer 令牌。
     */
    private static final Pattern SECRET = Pattern.compile("(sk-[A-Za-z0-9_\\-]{6})[A-Za-z0-9_\\-]+|(Bearer\\s+)\\S+");

    /**
     * 地址脱敏：不回显供应商私有地址。
     */
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    /**
     * 厂商；用于日志。
     */
    private final String provider;

    /**
     * 厂商错误码；没有时为空。
     */
    private final @Nullable String upstreamCode;

    /**
     * @param errorCode    nexus 错误码
     * @param provider     模型供应商
     * @param upstreamCode 厂商错误码；可空
     * @param message      厂商原文（已脱敏、截断）
     * @param cause        原始异常
     */
    private UpstreamException(NexusErrorCode errorCode, String provider, @Nullable String upstreamCode, String message, Throwable cause) {
        super(errorCode, cause, provider, message);
        this.provider = provider;
        this.upstreamCode = upstreamCode;
    }

    /**
     * 沿异常链识别上游错误。
     *
     * @param ex       调用异常
     * @param provider 模型供应商
     * @return 上游错误；识别不了返回 {@code null}
     */
    public static @Nullable UpstreamException of(Throwable ex, String provider) {
        for (Throwable t = ex; Objects.nonNull(t); t = t.getCause()) {
            switch (t) {
                case OpenAIServiceException e -> {
                    Map<?, ?> body = bodyOf(() -> e.body().convert(Map.class));
                    String code = e.code().or(e::type).orElse(null);
                    return recognized(e.statusCode(), code, messageOf(body, e), provider, ex);
                }
                case AnthropicServiceException e -> {
                    Map<?, ?> body = bodyOf(() -> e.body().convert(Map.class));
                    String code = e.type().map(Object::toString).orElse(null);
                    return recognized(e.statusCode(), code, messageOf(body, e), provider, ex);
                }
                case ApiException e -> {
                    // Gemini：code() 是 HTTP 状态码，status() 是厂商状态串
                    return recognized(e.code(), e.status(), clean(e.message()), provider, ex);
                }
                case ArkHttpException e -> {
                    // 方舟：statusCode / code 为字段；getMessage() 覆盖为 toString，内含原文
                    return recognized(e.statusCode, e.code, clean(e.getMessage()), provider, ex);
                }
                case RestClientResponseException e -> {
                    Map<?, ?> body = bodyOf(() -> JSON.str2map(e.getResponseBodyAsString()));
                    String code = Objects.toString(nested(body, "code"), null);
                    return recognized(e.getStatusCode().value(), code, messageOf(body, e), provider, ex);
                }
                case OpenAIInvalidDataException e -> {
                    // 上游 200 但响应体不符合协议（如缺 choices）：附带原始响应便于排查
                    String raw = Objects.requireNonNullElse(UpstreamTrace.take(), "");
                    return new UpstreamException(NexusErrorCode.UPSTREAM_INVALID_RESPONSE, provider, null,
                        clean(e.getMessage() + "；原始响应：" + raw), ex);
                }
                case SocketTimeoutException _, HttpTimeoutException _, TimeoutException _ -> {
                    return new UpstreamException(NexusErrorCode.UPSTREAM_TIMEOUT, provider, null, clean(t.getMessage()), ex);
                }
                default -> {
                    // 继续沿 cause 查找
                }
            }
        }
        return null;
    }

    /**
     * 按上游状态码与厂商错误码选择 nexus 错误码。
     */
    private static UpstreamException recognized(int status, @Nullable String upstreamCode, String message,
                                                String provider, Throwable cause) {
        return new UpstreamException(errorCodeOf(status, upstreamCode), provider, upstreamCode, message, cause);
    }

    /**
     * @param status       上游 HTTP 状态码
     * @param upstreamCode 厂商错误码；可空
     * @return nexus 错误码
     */
    private static NexusErrorCode errorCodeOf(int status, @Nullable String upstreamCode) {
        if (Objects.nonNull(upstreamCode) && QUOTA_CODES.contains(upstreamCode)) {
            return NexusErrorCode.UPSTREAM_QUOTA;
        }
        if (Objects.nonNull(upstreamCode) && CONTEXT_CODES.contains(upstreamCode)) {
            return NexusErrorCode.UPSTREAM_CONTEXT_OVERFLOW;
        }
        if (Objects.nonNull(upstreamCode) && upstreamCode.endsWith(UNSAFE_CODE_SUFFIX)) {
            return NexusErrorCode.UPSTREAM_REJECTED;
        }
        return switch (OpenAiErrorBody.kindOf(status, null)) {
            case QUOTA_EXCEEDED -> NexusErrorCode.UPSTREAM_QUOTA;
            case UNAUTHENTICATED, PERMISSION_DENIED -> NexusErrorCode.UPSTREAM_AUTH;
            case NOT_FOUND -> NexusErrorCode.UPSTREAM_NOT_FOUND;
            case RATE_LIMITED -> NexusErrorCode.UPSTREAM_RATE_LIMITED;
            case TIMEOUT -> NexusErrorCode.UPSTREAM_TIMEOUT;
            case INVALID_ARGUMENT, CONFLICT, FAILED_PRECONDITION, PAYLOAD_TOO_LARGE, CANCELLED ->
                NexusErrorCode.UPSTREAM_REJECTED;
            case INTERNAL, UNIMPLEMENTED, UPSTREAM_FAILED, UNAVAILABLE -> NexusErrorCode.UPSTREAM_FAILED;
        };
    }

    /**
     * 安全读取错误体；格式不符返回空 Map。
     */
    private static Map<?, ?> bodyOf(MapReader reader) {
        try {
            return Objects.requireNonNullElse(reader.get(), Map.of());
        } catch (RuntimeException _) {
            return Map.of();
        }
    }

    /**
     * 错误体读取；允许返回 {@code null}。
     */
    @FunctionalInterface
    private interface MapReader {
        @Nullable Map<?, ?> get();
    }

    /**
     * 取错误原文：优先 {@code error.message}，其次 {@code message}，都没有用异常信息。
     */
    private static String messageOf(Map<?, ?> body, Throwable fallback) {
        Object message = nested(body, "message");
        return clean(Objects.nonNull(message) ? message.toString() : fallback.getMessage());
    }

    /**
     * 读取 {@code error.<key>}，没有时读顶层 {@code <key>}。
     */
    private static @Nullable Object nested(Map<?, ?> body, String key) {
        if (body.get("error") instanceof Map<?, ?> error && Objects.nonNull(error.get(key))) {
            return error.get(key);
        }
        return body.get(key);
    }

    /**
     * 脱敏（密钥、地址）并截断原文。
     */
    private static String clean(@Nullable String message) {
        String text = SECRET.matcher(Strings.defaultIfBlank(message, "")).replaceAll("$1$2***");
        text = URL.matcher(text).replaceAll("[url]");
        return text.length() > MESSAGE_MAX ? text.substring(0, MESSAGE_MAX) : text;
    }
}
