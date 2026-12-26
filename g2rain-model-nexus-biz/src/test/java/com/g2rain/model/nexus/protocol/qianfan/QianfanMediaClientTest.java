package com.g2rain.model.nexus.protocol.qianfan;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.enums.VideoImageRole;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.support.SupportConstants;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 用本机 HTTP 服务代替千帆，校验请求路径、请求体与响应映射。
 */
@DisplayName("QianfanMediaClient 请求与响应映射")
class QianfanMediaClientTest {

    private static final String V4_PATH = "/beta/video/generations/qianfan-video/m-series";

    private final QianfanMediaClient mediaClient = new QianfanMediaClient();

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
    @DisplayName("ERNIE-Image 走独立路径，地址末尾的 /v2 被去掉")
    void ernieImage() {
        reply = "{\"id\":\"as-1\",\"created\":1,\"data\":[{\"url\":\"https://example.com/a.png\"}]}";
        ImageGenerationRequest request = imageRequest();
        request.setSize("1376x768");

        ImageGenerationResponse response = generate(endpoint("ernie-image-turbo", null), request);

        assertEquals("POST /v2/ernie-image/images/generations", requestLine);
        assertEquals("Bearer test-key", authorization);
        assertEquals("画一只猫", body().get("prompt"));
        assertEquals("1376x768", body().get("size"));
        assertEquals("https://example.com/a.png", response.getData().getFirst().getUrl());
        assertNull(response.getUsage());
    }

    @Test
    @DisplayName("蒸汽机 Air-Image 走独立路径")
    void airImage() {
        reply = "{\"data\":[{\"url\":\"https://example.com/a.png\"}]}";

        ImageGenerationResponse response = generate(endpoint("musesteamer-air-image", null), imageRequest());

        assertEquals("POST /v2/musesteamer/images/generations", requestLine);
        assertEquals("musesteamer-air-image", body().get("model"));
        assertEquals("https://example.com/a.png", response.getData().getFirst().getUrl());
    }

    @Test
    @DisplayName("通用文生图：附加参数只补缺失字段")
    void genericImageMergesExtraBody() {
        ImageGenerationRequest request = imageRequest();
        request.setSize("1024x1024");

        ImageGenerationResponse response =
            generate(endpoint("qwen-image", Map.of("size", "512x512", "steps", 20)), request);

        assertEquals("POST /v2/images/generations", requestLine);
        assertEquals("1024x1024", body().get("size"));
        assertEquals(20, ((Number) body().get("steps")).intValue());
        assertEquals(0, response.getData().size());
    }

    @Test
    @DisplayName("编辑模型带参考图走 edits：单图传字符串，多图传数组")
    void imageEdits() {
        ImageGenerationRequest request = imageRequest();
        request.setImages(List.of("data:image/png;base64,AA"));
        generate(endpoint("ernie-irag-edit", null), request);
        assertEquals("POST /v2/images/edits", requestLine);
        assertEquals("data:image/png;base64,AA", body().get("image"));
        assertEquals("variation", body().get("feature"));

        request.setImages(List.of("a", "b"));
        generate(endpoint("qwen-image-edit", null), request);
        assertEquals(List.of("a", "b"), body().get("image"));
        assertFalse(body().containsKey("feature"));
    }

    @Test
    @DisplayName("非编辑模型带参考图报 MODEL_INPUT_UNSUPPORTED")
    void rejectsReferenceImage() {
        ImageGenerationRequest request = imageRequest();
        request.setImages(List.of("a"));

        BusinessException ex = assertThrows(BusinessException.class,
            () -> generate(endpoint("ernie-image-turbo", null), request));

        assertEquals(NexusErrorCode.MODEL_INPUT_UNSUPPORTED.code(), ex.getErrorCode());
        assertNull(requestLine);
    }

    @Test
    @DisplayName("V4 文生视频补齐必填项，任务 ID 取自 data")
    void submitV4() {
        reply = "{\"code\":0,\"message\":\"\",\"data\":{\"task_id\":\"t-1\",\"task_status\":\"submitted\"}}";

        VideoGenerationResponse response = submit(endpoint("qianfan-video-v4", null), videoRequest());

        assertEquals("POST " + V4_PATH, requestLine);
        assertEquals(5, ((Number) body().get("duration")).intValue());
        assertEquals("768P", body().get("resolution"));
        assertEquals("16:9", body().get("ratio"));
        assertEquals("t-1", response.getId());
        assertEquals(SupportConstants.VIDEO_STATUS_QUEUED, response.getStatus());
    }

    @Test
    @DisplayName("V4 带图：请求与附加参数优先于缺省值，角色按用法映射")
    void submitV4WithImage() {
        reply = "{\"code\":0,\"data\":{\"task_id\":\"t-1\"}}";
        VideoGenerationRequest request = videoRequest();
        request.setSeconds("8");
        request.setImages(List.of("https://example.com/a.png"));
        request.setImageRole(VideoImageRole.REFERENCE);

        submit(endpoint("qianfan-video-v4", Map.of("resolution", "2K")), request);

        assertEquals(8, ((Number) body().get("duration")).intValue());
        assertEquals("2K", body().get("resolution"));
        assertFalse(body().containsKey("ratio"));
        Map<?, ?> image = (Map<?, ?>) ((List<?>) body().get("content")).get(1);
        assertEquals("reference_image", image.get("role"));
        assertEquals("https://example.com/a.png", ((Map<?, ?>) image.get("image_url")).get("url"));
    }

    @Test
    @DisplayName("V4 业务码非 0 报 UPSTREAM_REJECTED")
    void submitV4Failure() {
        reply = "{\"code\":1201,\"message\":\"duration invalid\"}";

        BusinessException ex = assertThrows(BusinessException.class,
            () -> submit(endpoint("qianfan-video-v4", null), videoRequest()));

        assertEquals(NexusErrorCode.UPSTREAM_REJECTED.code(), ex.getErrorCode());
    }

    @Test
    @DisplayName("V4 查询以 task 内的状态为准")
    void queryV4() {
        reply = "{\"status\":\"success\",\"task\":{\"id\":\"t-1\",\"status\":\"running\"}}";
        assertEquals(SupportConstants.VIDEO_STATUS_IN_PROGRESS, query("qianfan-video-v4").getStatus());
        assertEquals("GET " + V4_PATH + "?task_id=t-1", requestLine);

        reply = "{\"status\":\"success\",\"task\":{\"id\":\"t-1\",\"status\":\"succeeded\","
            + "\"content\":{\"url\":\"https://example.com/v.mp4\"}}}";
        VideoGenerationResponse completed = query("qianfan-video-v4");
        assertEquals(SupportConstants.VIDEO_STATUS_COMPLETED, completed.getStatus());
        assertEquals("https://example.com/v.mp4", completed.getUrl());

        reply = "{\"status\":\"success\",\"task\":{\"id\":\"t-1\",\"status\":\"failed\","
            + "\"error\":{\"code\":\"x\",\"message\":\"boom\"}}}";
        VideoGenerationResponse failed = query("qianfan-video-v4");
        assertEquals(SupportConstants.VIDEO_STATUS_FAILED, failed.getStatus());
        assertEquals("boom", failed.getError());
    }

    @Test
    @DisplayName("蒸汽机：不带角色与比例，结果在顶层")
    void musesteamer() {
        reply = "{\"id\":\"as-1\",\"task_id\":\"t-1\"}";
        VideoGenerationRequest request = videoRequest();
        request.setSize("1280x720");
        request.setImages(List.of("data:image/png;base64,AA"));
        request.setImageRole(VideoImageRole.FIRST_FRAME);

        assertEquals("t-1", submit(endpoint("musesteamer-2.1-turbo-i2v", null), request).getId());
        assertEquals("POST /video/generations", requestLine);
        assertFalse(body().containsKey("ratio"));
        assertFalse(((Map<?, ?>) ((List<?>) body().get("content")).get(1)).containsKey("role"));

        reply = "{\"task_id\":\"t-1\",\"status\":\"succeeded\",\"content\":{\"video_url\":\"https://example.com/v.mp4\"},"
            + "\"duration\":5,\"width\":1280}";
        VideoGenerationResponse response = query("musesteamer-2.1-turbo-i2v");
        assertEquals("GET /video/generations?task_id=t-1", requestLine);
        assertEquals("https://example.com/v.mp4", response.getUrl());
    }

    @Test
    @DisplayName("ERNIE-Wizshot-ME-2.0：提交与查询路径不同，图片作为分镜图")
    void wizshot() {
        reply = "{\"id\":\"as-1\",\"task_id\":\"t-1\"}";
        VideoGenerationRequest request = videoRequest();
        request.setSize("720x1280");
        request.setImages(List.of("https://example.com/a.png"));
        request.setImageRole(VideoImageRole.FIRST_FRAME);

        submit(endpoint("ernie-wizshot-me-2.0", null), request);
        assertEquals("POST /v2/mm/ernie", requestLine);
        assertEquals("9:16", body().get("ratio"));
        assertEquals("shot_image", ((Map<?, ?>) ((List<?>) body().get("content")).get(1)).get("role"));

        reply = "{\"task_id\":\"t-1\",\"status\":\"processing\"}";
        assertEquals(SupportConstants.VIDEO_STATUS_IN_PROGRESS, query("ernie-wizshot-me-2.0").getStatus());
        assertEquals("GET /v2/mm/ernie/tasks?task_id=t-1", requestLine);
    }

    @Test
    @DisplayName("ERNIE-Wizshot-R1：图片不带角色，结果与错误在顶层")
    void wizshotR1() {
        reply = "{\"id\":\"as-1\",\"task_id\":\"t-1\"}";
        VideoGenerationRequest request = videoRequest();
        request.setSeconds("10");
        request.setSize("16:9");
        request.setImages(List.of("data:image/png;base64,AA"));
        request.setImageRole(VideoImageRole.REFERENCE);

        assertEquals("t-1", submit(endpoint("ernie-wizshot-r1", null), request).getId());
        assertEquals("POST /v2/mm/ernie", requestLine);
        assertEquals(10, ((Number) body().get("duration")).intValue());
        assertEquals("16:9", body().get("ratio"));
        assertFalse(((Map<?, ?>) ((List<?>) body().get("content")).get(1)).containsKey("role"));

        reply = "{\"task_id\":\"t-1\",\"status\":\"succeeded\",\"error\":null,"
            + "\"content\":{\"video_url\":\"https://example.com/v.mp4\"},\"usage\":{\"duration\":5.0}}";
        VideoGenerationResponse completed = query("ernie-wizshot-r1");
        assertEquals("GET /v2/mm/ernie/tasks?task_id=t-1", requestLine);
        assertEquals(SupportConstants.VIDEO_STATUS_COMPLETED, completed.getStatus());
        assertEquals("https://example.com/v.mp4", completed.getUrl());
        assertNull(completed.getError());

        reply = "{\"task_id\":\"t-1\",\"status\":\"failed\",\"content\":null,"
            + "\"error\":{\"code\":\"video_generation_output_unsafe\",\"message\":\"blocked\"}}";
        VideoGenerationResponse failed = query("ernie-wizshot-r1");
        assertEquals(SupportConstants.VIDEO_STATUS_FAILED, failed.getStatus());
        assertEquals("blocked", failed.getError());
    }

    @Test
    @DisplayName("必须带图的视频模型缺图时报 PARAM_INVALID，不调用上游")
    void videoRequiresImage() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> submit(endpoint("ernie-wizshot-r1", null), videoRequest()));

        assertEquals(NexusErrorCode.PARAM_INVALID.code(), ex.getErrorCode());
        assertNull(requestLine);
    }

    @Test
    @DisplayName("未接入的视频模型报 VIDEO_UNSUPPORTED")
    void unknownVideoModel() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> submit(endpoint("other-video", null), videoRequest()));

        assertEquals(NexusErrorCode.VIDEO_UNSUPPORTED.code(), ex.getErrorCode());
    }

    @Test
    @DisplayName("状态映射")
    void mapsVideoStatus() {
        assertEquals(SupportConstants.VIDEO_STATUS_QUEUED, QianfanMediaClient.mapVideoStatus(null));
        assertEquals(SupportConstants.VIDEO_STATUS_QUEUED, QianfanMediaClient.mapVideoStatus("pending"));
        assertEquals(SupportConstants.VIDEO_STATUS_FAILED, QianfanMediaClient.mapVideoStatus("cancelled"));
    }

    private ImageGenerationResponse generate(ModelEndpoint endpoint, ImageGenerationRequest request) {
        return mediaClient.generate(client(endpoint), endpoint, request);
    }

    private VideoGenerationResponse submit(ModelEndpoint endpoint, VideoGenerationRequest request) {
        return mediaClient.submit(client(endpoint), endpoint, request);
    }

    private VideoGenerationResponse query(String model) {
        ModelEndpoint endpoint = endpoint(model, null);
        return mediaClient.query(client(endpoint), endpoint, "t-1");
    }

    private RestClient client(ModelEndpoint endpoint) {
        return mediaClient.createClient(endpoint, Duration.ofSeconds(10)).model();
    }

    private Map<String, Object> body() {
        return JsonCodecFactory.instance().str2map(requestBody);
    }

    private static ImageGenerationRequest imageRequest() {
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setPrompt("画一只猫");
        return request;
    }

    private static VideoGenerationRequest videoRequest() {
        VideoGenerationRequest request = new VideoGenerationRequest();
        request.setPrompt("海边日落");
        return request;
    }

    private ModelEndpoint endpoint(String model, Map<String, Object> extraBody) {
        String baseUrl = "http://" + server.getAddress().getAddress().getHostAddress() + ":"
            + server.getAddress().getPort() + "/v2/";
        return new ModelEndpoint(1L, 10L, "QIANFAN", "baidu", baseUrl, "test-key", model, true, 1,
            null, null, null, null, extraBody);
    }
}
