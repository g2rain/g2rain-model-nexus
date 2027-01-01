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

    /**
     * 视频任务内容块类型：文本提示词。
     */
    private static final String CONTENT_TYPE_TEXT = "text";

    /**
     * 视频任务内容块类型：参考图。
     */
    private static final String CONTENT_TYPE_IMAGE_URL = "image_url";

    /**
     * 参考图用途：作为视频首帧。
     */
    private static final String IMAGE_ROLE_FIRST_FRAME = "first_frame";

    /**
     * 参考图用途：只作内容参考。
     */
    private static final String IMAGE_ROLE_REFERENCE = "reference_image";

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 固定为 {@link ModelProtocol#ARK}，须与存库 {@code protocol} 一致，供注册表按协议路由。
     * </p>
     *
     * @return {@link ModelProtocol#ARK}
     */
    @Override
    public ModelProtocol protocol() {
        return ModelProtocol.ARK;
    }

    /**
     * 创建方舟 SDK 客户端；{@code baseUrl} 为空时使用 SDK 缺省地址。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  读写超时与整次调用超时
     * @return 客户端句柄；{@code release} 关闭 SDK 线程池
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
     * 生成图片，有参考图时一并提交。
     * <p>
     * {@code n} 大于 1 时开启组图生成，{@code n} 为最多张数，实际张数由模型决定。
     * </p>
     *
     * @param client   已创建的方舟客户端
     * @param endpoint 接入端点
     * @param request  图片生成请求
     * @return 图片结果与用量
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
     * 提交视频生成任务：提示词在前，参考图依次追加在后。
     *
     * @param client   已创建的方舟客户端
     * @param endpoint 接入端点
     * @param request  视频生成请求；时长、比例无法识别时不下发，由上游取缺省
     * @return 含方舟任务 ID 的响应，状态固定为排队中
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
        Long duration = ModelProtocolSupport.parseSeconds(request.getSeconds());
        if (Objects.nonNull(duration)) {
            builder.duration(duration);
        }
        String ratio = ModelProtocolSupport.resolveVideoRatio(request.getSize());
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
     * {@link VideoImageRole} → 方舟 {@code Content.role}。
     *
     * @param imageRole 参考图用途；可空
     * @return 方舟 role；用途为空时返回 null，表示不设置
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
     * 查询视频生成任务。
     *
     * @param client   已创建的方舟客户端
     * @param endpoint 接入端点
     * @param taskId   方舟任务 ID
     * @return 最新状态；完成时含下载地址与用量，失败时含错误信息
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
     *
     * @param upstream 方舟响应
     * @return 图片列表（没有时为空列表）；上游返回用量时一并带上，输入 token 记 0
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
     *
     * @param upstream 方舟任务详情
     * @return 任务状态、下载地址、错误信息与用量；上游没有的字段为空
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
     *
     * @param arkStatus 方舟任务状态；空白视为排队中
     * @return OpenAI Videos 状态；取消与未知状态视为失败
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

    /**
     * OpenAI {@code response_format} → 方舟图片返回格式。
     *
     * @param responseFormat 请求值；空白按 {@code url}
     * @return 方舟格式；无法识别的取值原样下发，由上游校验
     */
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
}
