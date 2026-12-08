package com.g2rain.model.nexus.exception;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.exception.protocol.OpenAiErrorBody;
import com.g2rain.common.exception.protocol.OpenAiErrorType;
import com.g2rain.common.model.Result;
import com.g2rain.model.nexus.config.ModelNexusWebProperties;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.UpstreamException;
import com.g2rain.web.exception.RenderedError;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("OpenAI 错误渲染器测试")
class OpenAiErrorRendererTest {

    private OpenAiErrorRenderer renderer;

    private int lastStatus;

    @BeforeEach
    void setUp() {
        renderer = new OpenAiErrorRenderer(
            (ex, locale) -> Result.error(ex.getErrorKind(), ex.getErrorCode(), ex.getErrorMessage()),
            new ModelNexusWebProperties());
    }

    @Test
    @DisplayName("模型未启用为 422 与 invalid_request_error")
    void rendersInactiveModel() {
        OpenAiErrorBody body = render("/v1/chat/completions",
            new BusinessException(NexusErrorCode.MODEL_INACTIVE, "gpt"));

        assertEquals(422, lastStatus);
        assertEquals(OpenAiErrorType.INVALID_REQUEST, body.error().type());
        assertEquals(NexusErrorCode.MODEL_INACTIVE.code(), body.error().code());
    }

    @Test
    @DisplayName("资源不存在为 404 与 not_found_error")
    void rendersNotFound() {
        OpenAiErrorBody body = render("/v1/chat/completions",
            new BusinessException(SystemErrorCode.RESOURCE_NOT_FOUND, "model", "1"));

        assertEquals(404, lastStatus);
        assertEquals(OpenAiErrorType.NOT_FOUND, body.error().type());
    }

    @Test
    @DisplayName("上游 context_length_exceeded 透传厂商码")
    void rendersUpstreamVendorCode() {
        OpenAiErrorBody body = render("/v1/chat/completions", rest(400, "context_length_exceeded"));

        assertEquals(400, lastStatus);
        assertEquals("context_length_exceeded", body.error().code());
    }

    @Test
    @DisplayName("上游额度不足为 429 与 insufficient_quota")
    void rendersQuota() {
        OpenAiErrorBody body = render("/v1/chat/completions", rest(402, "insufficient_quota"));

        assertEquals(429, lastStatus);
        assertEquals(OpenAiErrorType.INSUFFICIENT_QUOTA, body.error().type());
    }

    @Test
    @DisplayName("非协议路径不支持")
    void rejectsOtherPaths() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/admin/models");

        assertFalse(renderer.supports(request));
        request.setRequestURI("/v1/chat/completions");
        assertTrue(renderer.supports(request));
    }

    private OpenAiErrorBody render(String path, BusinessException ex) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(path);
        assertTrue(renderer.supports(request));
        RenderedError rendered = renderer.render(ex, request);
        lastStatus = rendered.status();
        assertNotNull(rendered.body());
        return (OpenAiErrorBody) rendered.body();
    }

    private static UpstreamException rest(int status, String code) {
        String json = "{\"error\":{\"code\":\"" + code + "\",\"message\":\"m\"}}";
        RestClientResponseException ex = new RestClientResponseException(
            "m", status, "status", new HttpHeaders(), json.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        UpstreamException upstream = UpstreamException.of(ex, "openai");
        assertNotNull(upstream);
        return upstream;
    }
}
