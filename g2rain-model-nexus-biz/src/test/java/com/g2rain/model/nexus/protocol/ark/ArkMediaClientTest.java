package com.g2rain.model.nexus.protocol.ark;

import com.g2rain.model.nexus.support.SupportConstants;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskResponse;
import com.volcengine.ark.runtime.model.content.generation.TaskStatus;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("ArkMediaClient 响应映射")
class ArkMediaClientTest {

    @Test
    @DisplayName("图片 url 结果映射")
    void mapsImageUrl() {
        ImagesResponse.Image image = new ImagesResponse.Image();
        image.setUrl("https://example.com/a.png");
        ImagesResponse upstream = new ImagesResponse();
        upstream.setData(List.of(image));
        ImagesResponse.Usage usage = new ImagesResponse.Usage();
        usage.setOutputTokens(12);
        usage.setTotalTokens(12);
        usage.setGeneratedImages(1);
        upstream.setUsage(usage);

        ImageGenerationResponse response = ArkMediaClient.toImageResponse(upstream);

        assertEquals(1, response.getData().size());
        assertEquals("https://example.com/a.png", response.getData().getFirst().getUrl());
        assertNull(response.getData().getFirst().getB64Json());
        assertEquals(12, response.getUsage().getTotalTokens());
        assertEquals(12, response.getUsage().getCompletionTokens());
    }

    @Test
    @DisplayName("图片 b64_json 结果映射")
    void mapsImageB64() {
        ImagesResponse.Image image = new ImagesResponse.Image();
        image.setB64Json("abc123");
        ImagesResponse upstream = new ImagesResponse();
        upstream.setData(List.of(image));

        ImageGenerationResponse response = ArkMediaClient.toImageResponse(upstream);

        assertEquals("abc123", response.getData().getFirst().getB64Json());
        assertNull(response.getData().getFirst().getUrl());
    }

    @Test
    @DisplayName("视频状态映射")
    void mapsVideoStatus() {
        assertEquals(SupportConstants.VIDEO_STATUS_QUEUED, ArkMediaClient.mapVideoStatus(TaskStatus.QUEUED));
        assertEquals(SupportConstants.VIDEO_STATUS_IN_PROGRESS, ArkMediaClient.mapVideoStatus(TaskStatus.RUNNING));
        assertEquals(SupportConstants.VIDEO_STATUS_COMPLETED, ArkMediaClient.mapVideoStatus(TaskStatus.SUCCEEDED));
        assertEquals(SupportConstants.VIDEO_STATUS_FAILED, ArkMediaClient.mapVideoStatus(TaskStatus.FAILED));
        assertEquals(SupportConstants.VIDEO_STATUS_FAILED, ArkMediaClient.mapVideoStatus(TaskStatus.CANCELLED));
    }

    @Test
    @DisplayName("视频完成响应含 url 与用量")
    void mapsCompletedVideo() {
        GetContentGenerationTaskResponse upstream = new GetContentGenerationTaskResponse();
        upstream.setId("task-1");
        upstream.setStatus(TaskStatus.SUCCEEDED);
        GetContentGenerationTaskResponse.Content content = new GetContentGenerationTaskResponse.Content();
        content.setVideoUrl("https://example.com/v.mp4");
        upstream.setContent(content);
        GetContentGenerationTaskResponse.Usage usage = new GetContentGenerationTaskResponse.Usage();
        usage.setCompletionTokens(100);
        usage.setTotalTokens(100);
        upstream.setUsage(usage);

        VideoGenerationResponse response = ArkMediaClient.toVideoResponse(upstream);

        assertEquals("task-1", response.getId());
        assertEquals(SupportConstants.VIDEO_STATUS_COMPLETED, response.getStatus());
        assertEquals("https://example.com/v.mp4", response.getUrl());
        assertEquals(100, response.getUsage().getTotalTokens());
    }
}
