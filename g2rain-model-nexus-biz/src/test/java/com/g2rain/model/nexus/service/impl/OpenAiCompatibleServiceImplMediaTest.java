package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.model.nexus.dao.VideoTaskDao;
import com.g2rain.model.nexus.dao.po.VideoTaskPo;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.ModelServiceProfileSelectDto;
import com.g2rain.model.nexus.dto.ModelUsageRecordDto;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.dto.VideoTaskAddDto;
import com.g2rain.model.nexus.enums.VideoImageRole;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import com.g2rain.model.nexus.service.VideoTaskService;
import com.g2rain.model.nexus.support.SupportConstants;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import com.g2rain.model.nexus.vo.VideoTaskVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("OpenAiCompatibleServiceImpl 图片与视频")
class OpenAiCompatibleServiceImplMediaTest {

    private final OpenAiCompatibleServiceImpl service = new OpenAiCompatibleServiceImpl();
    private final ModelServiceProfileService profileService = mock(ModelServiceProfileService.class);
    private final ModelUsageRecordService usageRecordService = mock(ModelUsageRecordService.class);
    private final VideoTaskService videoTaskService = mock(VideoTaskService.class);
    private final VideoTaskDao videoTaskDao = mock(VideoTaskDao.class);
    private final ModelClientRegistry registry = mock(ModelClientRegistry.class);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "modelServiceProfileService", profileService);
        ReflectionTestUtils.setField(service, "modelUsageRecordService", usageRecordService);
        ReflectionTestUtils.setField(service, "videoTaskService", videoTaskService);
        ReflectionTestUtils.setField(service, "videoTaskDao", videoTaskDao);
        ReflectionTestUtils.setField(service, "modelClientRegistry", registry);
    }

    @Test
    @DisplayName("图片生成记用量含 imageCount")
    void generateImageRecordsImageCount() {
        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));

        ImageGenerationResponse.ImageData data = new ImageGenerationResponse.ImageData();
        data.setUrl("https://example.com/a.png");
        ImageGenerationResponse response = new ImageGenerationResponse();
        response.setData(List.of(data, data));
        ImageGenerationResponse.Usage usage = new ImageGenerationResponse.Usage();
        usage.setPromptTokens(0);
        usage.setCompletionTokens(8);
        usage.setTotalTokens(8);
        response.setUsage(usage);
        when(registry.generateImage(any(), any())).thenReturn(response);

        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("seedream");
        request.setPrompt("a cat");
        service.generateImage(request);

        ArgumentCaptor<ModelUsageRecordDto> captor = ArgumentCaptor.forClass(ModelUsageRecordDto.class);
        verify(usageRecordService).save(captor.capture());
        assertEquals(2, captor.getValue().getImageCount());
        assertEquals(8, captor.getValue().getTotalTokens());
    }

    @Test
    @DisplayName("语音识别按 ASR 类型取端点并透传音频，不记用量")
    void transcribeRoutesByAsrType() {
        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));
        TranscriptionResponse response = new TranscriptionResponse();
        response.setText("你好");
        byte[] audio = {1, 2, 3};
        when(registry.transcribe(endpoint, audio)).thenReturn(response);

        TranscriptionResponse actual = service.transcribe(
            new MockMultipartFile("file", "voice.wav", "audio/wav", audio), null);

        assertEquals("你好", actual.getText());
        ArgumentCaptor<ModelServiceProfileSelectDto> captor = ArgumentCaptor.forClass(ModelServiceProfileSelectDto.class);
        verify(profileService).selectEndpoints(captor.capture());
        assertEquals("ASR", captor.getValue().getModelType());
        verify(usageRecordService, never()).save(any());
    }

    @Test
    @DisplayName("空音频直接拒绝，不调用厂商")
    void transcribeRejectsEmptyFile() {
        MockMultipartFile empty = new MockMultipartFile("file", "voice.wav", "audio/wav", new byte[0]);
        assertThrows(BusinessException.class, () -> service.transcribe(empty, null));
        verify(registry, never()).transcribe(any(), any());
    }

    @Test
    @DisplayName("视频提交写 video_task")
    void submitVideoPersistsTask() {
        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));

        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId("provider-task-1");
        response.setStatus(SupportConstants.VIDEO_STATUS_QUEUED);
        when(registry.submitVideo(any(), any())).thenReturn(response);

        VideoGenerationRequest request = new VideoGenerationRequest();
        request.setModel("seedance");
        request.setPrompt("a dog runs");
        service.submitVideo(request);

        ArgumentCaptor<VideoTaskAddDto> captor = ArgumentCaptor.forClass(VideoTaskAddDto.class);
        verify(videoTaskService).add(captor.capture());
        assertEquals(11L, captor.getValue().getProfileId());
        assertEquals("provider-task-1", captor.getValue().getProviderTaskId());
        assertEquals(SupportConstants.VIDEO_STATUS_QUEUED, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("图片生成带参考图透传 images")
    void generateImagePassesReferenceImages() {
        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));

        ImageGenerationResponse.ImageData data = new ImageGenerationResponse.ImageData();
        data.setUrl("https://example.com/a.png");
        ImageGenerationResponse response = new ImageGenerationResponse();
        response.setData(List.of(data));
        when(registry.generateImage(any(), any())).thenReturn(response);

        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("seedream");
        request.setPrompt("a cat");
        request.setImages(List.of("data:image/png;base64,abc", "https://cdn.example/ref.png"));
        service.generateImage(request);

        ArgumentCaptor<ImageGenerationRequest> captor = ArgumentCaptor.forClass(ImageGenerationRequest.class);
        verify(registry).generateImage(any(), captor.capture());
        assertEquals(List.of("data:image/png;base64,abc", "https://cdn.example/ref.png"),
            captor.getValue().getImages());
    }

    @Test
    @DisplayName("视频提交带参考图透传 images 与 imageRole")
    void submitVideoPassesReferenceImages() {
        ModelEndpoint endpoint = endpoint();
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));

        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId("provider-task-ref");
        response.setStatus(SupportConstants.VIDEO_STATUS_QUEUED);
        when(registry.submitVideo(any(), any())).thenReturn(response);

        VideoGenerationRequest request = new VideoGenerationRequest();
        request.setModel("seedance");
        request.setPrompt("a dog runs");
        request.setImages(List.of("data:image/png;base64,abc"));
        request.setImageRole(VideoImageRole.FIRST_FRAME);
        service.submitVideo(request);

        ArgumentCaptor<VideoGenerationRequest> captor = ArgumentCaptor.forClass(VideoGenerationRequest.class);
        verify(registry).submitVideo(any(), captor.capture());
        assertEquals(List.of("data:image/png;base64,abc"), captor.getValue().getImages());
        assertEquals(VideoImageRole.FIRST_FRAME, captor.getValue().getImageRole());
    }

    @Test
    @DisplayName("视频重复查询已完成只记一次用量")
    void queryCompletedRecordsUsageOnce() {
        ModelEndpoint endpoint = endpoint();
        VideoTaskVo task = new VideoTaskVo();
        task.setId(99L);
        task.setProfileId(11L);
        task.setProviderTaskId("provider-task-1");
        task.setStatus(SupportConstants.VIDEO_STATUS_IN_PROGRESS);
        when(videoTaskService.selectList(any())).thenReturn(List.of(task));
        when(profileService.selectEndpoints(any())).thenReturn(List.of(endpoint));

        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId("provider-task-1");
        response.setStatus(SupportConstants.VIDEO_STATUS_COMPLETED);
        response.setUrl("https://example.com/v.mp4");
        VideoGenerationResponse.Usage usage = new VideoGenerationResponse.Usage();
        usage.setCompletionTokens(50);
        usage.setTotalTokens(50);
        response.setUsage(usage);
        when(registry.queryVideo(any(), any())).thenReturn(response);
        when(videoTaskDao.markCompleted(any())).thenReturn(1).thenReturn(0);

        service.queryVideo("provider-task-1");
        service.queryVideo("provider-task-1");

        verify(videoTaskDao, times(2)).markCompleted(any(VideoTaskPo.class));
        verify(usageRecordService, times(1)).save(any(ModelUsageRecordDto.class));
        verify(videoTaskDao, never()).update(any());
    }

    private static ModelEndpoint endpoint() {
        return new ModelEndpoint(
            11L, 22L, "ARK", "volcengine", "https://example.com",
            "sk-test", "media-model", true, 1, null, null, null, null, null
        );
    }
}
