package com.g2rain.model.nexus.protocol;

import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.google.genai.errors.ApiException;
import com.openai.errors.OpenAIInvalidDataException;
import com.volcengine.ark.runtime.exception.ArkAPIError;
import com.volcengine.ark.runtime.exception.ArkHttpException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("上游异常分类测试")
class UpstreamExceptionTest {

    @Test
    @DisplayName("状态码与额度不足厂商码归入对应错误码")
    void classifiesByStatusAndQuotaCode() {
        assertKind(402, null, NexusErrorCode.UPSTREAM_QUOTA);
        assertKind(400, "insufficient_quota", NexusErrorCode.UPSTREAM_QUOTA);
        assertKind(500, "billing_error", NexusErrorCode.UPSTREAM_QUOTA);
        assertKind(401, null, NexusErrorCode.UPSTREAM_AUTH);
        assertKind(403, null, NexusErrorCode.UPSTREAM_AUTH);
        assertKind(403, "video_generation_prompt_unsafe", NexusErrorCode.UPSTREAM_REJECTED);
        assertKind(404, null, NexusErrorCode.UPSTREAM_NOT_FOUND);
        assertKind(410, null, NexusErrorCode.UPSTREAM_NOT_FOUND);
        assertKind(429, null, NexusErrorCode.UPSTREAM_RATE_LIMITED);
        assertKind(408, null, NexusErrorCode.UPSTREAM_TIMEOUT);
        assertKind(504, null, NexusErrorCode.UPSTREAM_TIMEOUT);
        assertKind(400, "context_length_exceeded", NexusErrorCode.UPSTREAM_CONTEXT_OVERFLOW);
        assertKind(400, "invalid_request_error", NexusErrorCode.UPSTREAM_REJECTED);
        assertKind(500, null, NexusErrorCode.UPSTREAM_FAILED);
        assertKind(503, null, NexusErrorCode.UPSTREAM_FAILED);
    }

    @Test
    @DisplayName("厂商码被保存")
    void keepsUpstreamCode() {
        UpstreamException upstream = rest(400, "context_length_exceeded");

        assertEquals("context_length_exceeded", upstream.getUpstreamCode());
        assertEquals(NexusErrorCode.UPSTREAM_CONTEXT_OVERFLOW.code(), upstream.getErrorCode());
    }

    @Test
    @DisplayName("响应体不合协议")
    void invalidDataUsesInvalidResponse() {
        UpstreamException upstream = UpstreamException.of(new OpenAIInvalidDataException("缺 choices"), "openai");

        assertNotNull(upstream);
        assertEquals(NexusErrorCode.UPSTREAM_INVALID_RESPONSE.code(), upstream.getErrorCode());
        assertNull(upstream.getUpstreamCode());
    }

    @Test
    @DisplayName("读超时")
    void readTimeoutUsesTimeout() {
        UpstreamException upstream = UpstreamException.of(new SocketTimeoutException("read timed out"), "openai");

        assertNotNull(upstream);
        assertEquals(NexusErrorCode.UPSTREAM_TIMEOUT.code(), upstream.getErrorCode());
        assertNull(upstream.getUpstreamCode());
    }

    @Test
    @DisplayName("Flux.timeout 转 UPSTREAM_TIMEOUT")
    void fluxTimeoutUsesTimeout() {
        UpstreamException upstream = UpstreamException.of(new java.util.concurrent.TimeoutException("idle"), "openai");

        assertNotNull(upstream);
        assertEquals(NexusErrorCode.UPSTREAM_TIMEOUT.code(), upstream.getErrorCode());
    }

    @Test
    @DisplayName("Gemini 用 code 作状态码、status 作厂商码")
    void geminiUsesCodeAsStatus() {
        UpstreamException upstream = UpstreamException.of(new ApiException(404, "NOT_FOUND", "missing"), "gemini");

        assertNotNull(upstream);
        assertEquals(NexusErrorCode.UPSTREAM_NOT_FOUND.code(), upstream.getErrorCode());
        assertEquals("NOT_FOUND", upstream.getUpstreamCode());
    }

    @Test
    @DisplayName("方舟 400 InvalidParameter 归入 UPSTREAM_REJECTED")
    void arkInvalidParameterUsesRejected() {
        ArkAPIError.ArkErrorDetails details =
            new ArkAPIError.ArkErrorDetails("不支持 3 秒时长", null, null, "InvalidParameter");
        ArkHttpException ex = new ArkHttpException(new ArkAPIError(details), null, 400, "req-1");
        UpstreamException upstream = UpstreamException.of(ex, "ark");

        assertNotNull(upstream);
        assertEquals(NexusErrorCode.UPSTREAM_REJECTED.code(), upstream.getErrorCode());
        assertEquals("InvalidParameter", upstream.getUpstreamCode());
    }

    private static void assertKind(int status, String code, NexusErrorCode expected) {
        UpstreamException upstream = rest(status, code);
        assertEquals(expected.code(), upstream.getErrorCode());
    }

    private static UpstreamException rest(int status, String code) {
        String json = code == null ? "{}" : "{\"error\":{\"code\":\"" + code + "\",\"message\":\"m\"}}";
        RestClientResponseException ex = new RestClientResponseException(
            "m", status, "status", new HttpHeaders(), json.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        UpstreamException upstream = UpstreamException.of(ex, "openai");
        assertNotNull(upstream);
        return upstream;
    }
}
