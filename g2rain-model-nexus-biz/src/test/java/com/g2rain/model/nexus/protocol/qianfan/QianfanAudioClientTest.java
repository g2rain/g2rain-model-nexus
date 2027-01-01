package com.g2rain.model.nexus.protocol.qianfan;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 用本机 HTTP 服务代替千帆，校验请求路径、请求体、响应映射与错误归类。
 */
@DisplayName("QianfanAudioClient 语音识别")
class QianfanAudioClientTest {

    private static final byte[] AUDIO = {1, 2, 3, 4};

    private final QianfanAudioClient audioClient = new QianfanAudioClient();

    private HttpServer server;

    private volatile String reply = "{}";

    private volatile String requestLine;

    private volatile String authorization;

    private volatile String requestBody;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requestLine = exchange.getRequestMethod() + " " + exchange.getRequestURI();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("请求与响应映射")
    void transcribe() {
        reply = "{\"error_code\":0,\"error_message\":\"请求成功\",\"audio_duration\":1300,\"result\":[\"北京天气怎么样\"]}";

        TranscriptionResponse response = transcribe(null);

        assertEquals("POST /rest/2.0/speech/publiccloudspeech/v1/asr/topspeed", requestLine);
        assertEquals("Bearer test-key", authorization);
        Map<String, Object> body = body();
        assertEquals(16000, ((Number) body.get("rate")).intValue());
        assertEquals("qianfan-asr-v1", body.get("model"));
        assertEquals("g2rain-1", body.get("cuid"));
        assertEquals(Base64.getEncoder().encodeToString(AUDIO), body.get("speech"));
        assertEquals(1, ((Number) body.get("smooth_text")).intValue());
        assertEquals("北京天气怎么样", response.getText());
        assertEquals(1.3D, response.getDuration());
    }

    @Test
    @DisplayName("附加参数可关闭文本顺滑，但不能覆盖音频")
    void extraBody() {
        reply = "{\"error_code\":0,\"result\":[\"好\"]}";

        transcribe(Map.of("smooth_text", 0, "speech", "x"));

        assertEquals(0, ((Number) body().get("smooth_text")).intValue());
        assertEquals(Base64.getEncoder().encodeToString(AUDIO), body().get("speech"));
    }

    @Test
    @DisplayName("没有识别结果时返回空串")
    void emptyResult() {
        reply = "{\"error_code\":0,\"result\":[]}";
        assertEquals("", transcribe(null).getText());
    }

    @Test
    @DisplayName("HTTP 200 里的错误码按类别归类")
    void errorCodes() {
        assertErrorCode("{\"error_code\":110,\"error_msg\":\"Access token invalid\"}", NexusErrorCode.UPSTREAM_AUTH);
        assertErrorCode("{\"error_code\":19,\"error_msg\":\"limit\"}", NexusErrorCode.UPSTREAM_QUOTA);
        assertErrorCode("{\"error_code\":18,\"error_msg\":\"qps\"}", NexusErrorCode.UPSTREAM_RATE_LIMITED);
        assertErrorCode("{\"error_code\":3300,\"error_message\":\"bad audio\"}", NexusErrorCode.UPSTREAM_REJECTED);
        assertErrorCode("not json", NexusErrorCode.UPSTREAM_INVALID_RESPONSE);
    }

    private void assertErrorCode(String body, NexusErrorCode expected) {
        reply = body;
        BusinessException ex = assertThrows(BusinessException.class, () -> transcribe(null));
        assertEquals(expected.code(), ex.getErrorCode());
    }

    private TranscriptionResponse transcribe(@Nullable Map<String, Object> extraBody) {
        ModelEndpoint endpoint = new ModelEndpoint(
            1L, 10L, "QIANFAN", "百度千帆", "http://127.0.0.1:" + server.getAddress().getPort() + "/",
            "test-key", "qianfan-asr-v1", true, 1, null, null, null, null, extraBody
        );
        return audioClient.transcribe(
            audioClient.createClient(endpoint, Duration.ofSeconds(5)).model(), endpoint, AUDIO);
    }

    private Map<String, Object> body() {
        return JsonCodecFactory.instance().str2map(requestBody);
    }
}
