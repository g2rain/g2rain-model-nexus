package com.g2rain.model.nexus.protocol;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("ModelClientRegistry 媒体生成路由")
class ModelClientRegistryMediaTest {

    private ImageGenerator<Object> imageGenerator;
    private VideoGenerator<Object> videoGenerator;
    private ModelClientRegistry registry;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        imageGenerator = mock(ImageGenerator.class);
        videoGenerator = mock(VideoGenerator.class);
        when(imageGenerator.protocol()).thenReturn(ModelProtocol.ARK);
        when(videoGenerator.protocol()).thenReturn(ModelProtocol.ARK);
        when(imageGenerator.createClient(any(), any())).thenReturn(new ClientHandle<>(new Object(), () -> {
        }));
        when(videoGenerator.createClient(any(), any())).thenReturn(new ClientHandle<>(new Object(), () -> {
        }));

        UpstreamProperties properties = new UpstreamProperties();
        properties.getCache().setMaxSize(200);
        properties.getCache().setExpireAfterAccess(Duration.ofMinutes(30));
        properties.setCallTimeout(Duration.ofSeconds(300));

        registry = new ModelClientRegistry(List.of(), List.of(imageGenerator), List.of(videoGenerator), properties);
    }

    @Test
    @DisplayName("协议无图片生成器时报 IMAGE_UNSUPPORTED")
    void imageUnsupported() {
        ModelEndpoint endpoint = endpoint("OPENAI");
        BusinessException ex = assertThrows(BusinessException.class, () ->
            registry.generateImage(endpoint, new ImageGenerationRequest())
        );
        assertEquals(NexusErrorCode.IMAGE_UNSUPPORTED.code(), ex.getErrorCode());
    }

    @Test
    @DisplayName("协议无视频生成器时报 VIDEO_UNSUPPORTED")
    void videoUnsupported() {
        ModelEndpoint endpoint = endpoint("OPENAI");
        BusinessException ex = assertThrows(BusinessException.class, () ->
            registry.submitVideo(endpoint, new VideoGenerationRequest())
        );
        assertEquals(NexusErrorCode.VIDEO_UNSUPPORTED.code(), ex.getErrorCode());
    }

    @Test
    @DisplayName("ARK 协议走图片生成器")
    void routesImageToArk() {
        ModelEndpoint endpoint = endpoint("ARK");
        ImageGenerationResponse expected = new ImageGenerationResponse();
        when(imageGenerator.generate(any(), eq(endpoint), any())).thenReturn(expected);

        ImageGenerationResponse actual = registry.generateImage(endpoint, new ImageGenerationRequest());

        assertEquals(expected, actual);
        verify(imageGenerator).generate(any(), eq(endpoint), any());
    }

    @Test
    @DisplayName("ARK 协议走视频查询")
    void routesVideoQueryToArk() {
        ModelEndpoint endpoint = endpoint("ARK");
        VideoGenerationResponse expected = new VideoGenerationResponse();
        when(videoGenerator.query(any(), eq(endpoint), eq("t-1"))).thenReturn(expected);

        VideoGenerationResponse actual = registry.queryVideo(endpoint, "t-1");

        assertEquals(expected, actual);
        verify(videoGenerator).query(any(), eq(endpoint), eq("t-1"));
    }

    private static ModelEndpoint endpoint(String protocol) {
        return new ModelEndpoint(
            1L, 10L, protocol, "ark", "https://example.com",
            "sk-test", "model-1", true, 1, null, null, null, null, null
        );
    }
}
