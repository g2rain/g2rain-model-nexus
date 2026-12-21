package com.g2rain.model.nexus.protocol.ark;


import com.g2rain.common.utils.Collections;
import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.VideoImageRole;
import com.g2rain.model.nexus.protocol.ClientHandle;
import com.g2rain.model.nexus.protocol.ImageGenerator;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.ModelProtocolSupport;
import com.g2rain.model.nexus.protocol.VideoGenerator;
import com.g2rain.model.nexus.support.SupportConstants;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskRequest;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskResult;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskRequest;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskResponse;
import com.volcengine.ark.runtime.model.content.generation.TaskStatus;
import com.volcengine.ark.runtime.model.images.generation.GenerateImagesRequest;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.volcengine.ark.runtime.model.images.generation.ResponseFormat;
import com.volcengine.ark.runtime.service.ArkService;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 火山方舟媒体客户端：Seedream 图片生成与 Seedance 视频生成。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Component
public class ArkMediaClient implements ImageGenerator<ArkService>, VideoGenerator<ArkService> {

    private static final String CONTENT_TYPE_TEXT = "text";

    private static final String CONTENT_TYPE_IMAGE_URL = "image_url";

    private static final String IMAGE_ROLE_FIRST_FRAME = "first_frame";

    private static final String IMAGE_ROLE_REFERENCE = "reference_image";

    /**
     * {@inheritDoc}
     */
    @Override
    public ModelProtocol protocol() {
        return ModelProtocol.ARK;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ClientHandle<ArkService> createClient(ModelEndpoint endpoint, Duration timeout) {
        ArkService.Builder builder = ArkService.builder()
            .apiKey(endpoint.apiKey())
            .timeout(timeout)
            .callTimeout(timeout);
        String baseUrl = ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl());
        if (Strings.isNotBlank(baseUrl)) {
            builder.baseUrl(baseUrl);
        }
        ArkService service = builder.build();
        return new ClientHandle<>(service, service::shutdownExecutor);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ImageGenerationResponse generate(ArkService client, ModelEndpoint endpoint, ImageGenerationRequest request) {
        GenerateImagesRequest.Builder builder = GenerateImagesRequest.builder()
            .model(endpoint.modelName())
            .prompt(request.getPrompt())
            .responseFormat(resolveImageResponseFormat(request.getResponseFormat()));
        if (Strings.isNotBlank(request.getSize())) {
            builder.size(request.getSize());
        }
        if (Collections.isNotEmpty(request.getImages())) {
            builder.image(request.getImages());
        }
        Integer n = request.getN();
        if (Objects.nonNull(n) && n > 1) {
            GenerateImagesRequest.SequentialImageGenerationOptions options =
                new GenerateImagesRequest.SequentialImageGenerationOptions();
            options.setMaxImages(n);
            builder.sequentialImageGeneration("auto")
                .sequentialImageGenerationOptions(options);
        }

        ImagesResponse upstream = client.generateImages(builder.build());
        return toImageResponse(upstream);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public VideoGenerationResponse submit(ArkService client, ModelEndpoint endpoint, VideoGenerationRequest request) {
        List<CreateContentGenerationTaskRequest.Content> contents = new ArrayList<>();
        contents.add(CreateContentGenerationTaskRequest.Content.builder()
            .type(CONTENT_TYPE_TEXT)
            .text(request.getPrompt())
            .build());
        String mappedRole = mapImageRole(request.getImageRole());
        if (Collections.isNotEmpty(request.getImages())) {
            for (String image : request.getImages()) {
                CreateContentGenerationTaskRequest.Content.Builder imageContent =
                    CreateContentGenerationTaskRequest.Content.builder()
                        .type(CONTENT_TYPE_IMAGE_URL)
                        .imageUrl(new CreateContentGenerationTaskRequest.ImageUrl(image));
                if (Objects.nonNull(mappedRole)) {
                    imageContent.role(mappedRole);
                }
                contents.add(imageContent.build());
            }
        }
        CreateContentGenerationTaskRequest.Builder builder = CreateContentGenerationTaskRequest.builder()
            .model(endpoint.modelName())
            .content(contents);
        Long duration = parseSeconds(request.getSeconds());
        if (Objects.nonNull(duration)) {
            builder.duration(duration);
        }
        String ratio = resolveVideoRatio(request.getSize());
        if (Strings.isNotBlank(ratio)) {
            builder.ratio(ratio);
        }

        CreateContentGenerationTaskResult result = client.createContentGenerationTask(builder.build());
        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId(result.getId());
        response.setStatus(SupportConstants.VIDEO_STATUS_QUEUED);
        return response;
    }

    /**
     * {@link VideoImageRole} → 方舟 Content.role；为空不设 role。
     */
    private static @Nullable String mapImageRole(@Nullable VideoImageRole imageRole) {
        if (Objects.isNull(imageRole)) {
            return null;
        }

        return switch (imageRole) {
            case FIRST_FRAME -> IMAGE_ROLE_FIRST_FRAME;
            case REFERENCE -> IMAGE_ROLE_REFERENCE;
        };
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public VideoGenerationResponse query(ArkService client, ModelEndpoint endpoint, String taskId) {
        GetContentGenerationTaskResponse upstream = client.getContentGenerationTask(
            GetContentGenerationTaskRequest.builder().taskId(taskId).build()
        );
        return toVideoResponse(upstream);
    }

    /**
     * 将方舟图片响应映射为 OpenAI 风格响应。
     */
    static ImageGenerationResponse toImageResponse(ImagesResponse upstream) {
        ImageGenerationResponse response = new ImageGenerationResponse();
        List<ImagesResponse.Image> data = upstream.getData();
        if (Collections.isEmpty(data)) {
            response.setData(List.of());
        } else {
            List<ImageGenerationResponse.ImageData> items = new ArrayList<>(data.size());
            for (ImagesResponse.Image image : data) {
                ImageGenerationResponse.ImageData item = new ImageGenerationResponse.ImageData();
                item.setUrl(image.getUrl());
                item.setB64Json(image.getB64Json());
                items.add(item);
            }
            response.setData(items);
        }

        ImagesResponse.Usage usage = upstream.getUsage();
        if (Objects.nonNull(usage)) {
            ImageGenerationResponse.Usage usageVo = new ImageGenerationResponse.Usage();
            usageVo.setPromptTokens(0);
            usageVo.setCompletionTokens(usage.getOutputTokens());
            usageVo.setTotalTokens(usage.getTotalTokens());
            response.setUsage(usageVo);
        }
        return response;
    }

    /**
     * 将方舟视频任务响应映射为 OpenAI 风格响应（含状态映射）。
     */
    static VideoGenerationResponse toVideoResponse(GetContentGenerationTaskResponse upstream) {
        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId(upstream.getId());
        response.setStatus(mapVideoStatus(upstream.getStatus()));

        GetContentGenerationTaskResponse.Content content = upstream.getContent();
        if (Objects.nonNull(content)) {
            response.setUrl(content.getVideoUrl());
        }

        GetContentGenerationTaskResponse.ContentGenerationError error = upstream.getError();
        if (Objects.nonNull(error)) {
            response.setError(error.getMessage());
        }

        GetContentGenerationTaskResponse.Usage usage = upstream.getUsage();
        if (Objects.nonNull(usage)) {
            VideoGenerationResponse.Usage usageVo = new VideoGenerationResponse.Usage();
            usageVo.setCompletionTokens(usage.getCompletionTokens());
            usageVo.setTotalTokens(usage.getTotalTokens());
            response.setUsage(usageVo);
        }
        return response;
    }

    /**
     * 方舟任务状态 → OpenAI Videos 状态。
     */
    static String mapVideoStatus(@Nullable String arkStatus) {
        if (Strings.isBlank(arkStatus)) {
            return SupportConstants.VIDEO_STATUS_QUEUED;
        }
        if (TaskStatus.QUEUED.equalsIgnoreCase(arkStatus)) {
            return SupportConstants.VIDEO_STATUS_QUEUED;
        }
        if (TaskStatus.RUNNING.equalsIgnoreCase(arkStatus)) {
            return SupportConstants.VIDEO_STATUS_IN_PROGRESS;
        }
        if (TaskStatus.SUCCEEDED.equalsIgnoreCase(arkStatus)) {
            return SupportConstants.VIDEO_STATUS_COMPLETED;
        }
        return SupportConstants.VIDEO_STATUS_FAILED;
    }

    private static String resolveImageResponseFormat(@Nullable String responseFormat) {
        if (Strings.isBlank(responseFormat)
            || SupportConstants.IMAGE_RESPONSE_FORMAT_URL.equalsIgnoreCase(responseFormat.trim())) {
            return ResponseFormat.Url;
        }
        if (SupportConstants.IMAGE_RESPONSE_FORMAT_B64_JSON.equalsIgnoreCase(responseFormat.trim())) {
            return ResponseFormat.Base64;
        }
        return responseFormat.trim();
    }

    private static @Nullable Long parseSeconds(@Nullable String seconds) {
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
     * 将 OpenAI {@code size}（如 {@code 1280x720} / {@code 16:9}）转为方舟 {@code ratio}。
     */
    private static @Nullable String resolveVideoRatio(@Nullable String size) {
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
}
