package com.g2rain.model.nexus.controller;


import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.ExceptionProcessor;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.exception.protocol.OpenAiErrorBody;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.model.Result;
import com.g2rain.common.utils.Strings;
import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.model.nexus.api.OpenAiCompatibleApi;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.EmbeddingsRequest;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.RerankRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.protocol.UpstreamException;
import com.g2rain.model.nexus.service.OpenAiCompatibleService;
import com.g2rain.model.nexus.support.OpenAiChatServerConverter;
import com.g2rain.model.nexus.support.SseRelay;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
import com.g2rain.model.nexus.vo.EmbeddingsResponse;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.RerankResponse;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import jakarta.annotation.Resource;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OpenAI 兼容接口的 HTTP 入口。
 * <p>
 * 挂载前缀 {@code /v1}，实现 {@link OpenAiCompatibleApi} 的方法映射，
 * 将请求原样转交给 {@link OpenAiCompatibleService}，不做业务编排。
 *
 * @author alpha
 * @see OpenAiCompatibleApi
 * @see OpenAiCompatibleService
 * @since 2026/8/1
 */
@RestController
@RequestMapping("/v1")
public class OpenAiCompatibleController implements OpenAiCompatibleApi {

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    /**
     * OpenAI 兼容调用服务。
     */
    @Resource(name = "openAiCompatibleServiceImpl")
    private OpenAiCompatibleService openAiCompatibleService;

    /**
     * 业务异常本地化，供流式错误块使用。
     */
    @Resource
    private ExceptionProcessor exceptionProcessor;

    /**
     * 对话补全：按请求 {@code model} 路由到启用中的 LLM 接入配置并调用厂商。
     * <p>
     * {@code stream=true} 时返回 SSE；否则返回 JSON。
     * </p>
     *
     * @param request OpenAI 风格 chat.completions 请求体
     * @return {@link ChatCompletionResponse} 或 {@link org.springframework.web.servlet.mvc.method.annotation.SseEmitter}
     */
    @Override
    public Object chatCompletions(ChatCompletionRequest request) {
        if (!Boolean.TRUE.equals(request.getStream())) {
            return openAiCompatibleService.chat(request);
        }

        // 请求线程上的租户上下文；SSE 错误编码可能在其它线程，需显式带回
        PrincipalContext ctx = PrincipalContextHolder.get();
        // 开流前同步失败会直接抛出，走正常错误渲染
        Flux<ChatResponse> stream = openAiCompatibleService.stream(request);
        boolean includeUsage = OpenAiChatServerConverter.includeUsage(request.getStreamOptions());
        AtomicBoolean first = new AtomicBoolean(true);
        Flux<ChatCompletionResponse> chunks = stream
            .filter(response -> includeUsage || !OpenAiChatServerConverter.usageOnlyChunk(response))
            .map(response -> OpenAiChatServerConverter.toChunk(
                response, request.getModel(), first.getAndSet(false)
            ));

        return SseRelay.relay(
            chunks,
            chunk -> Objects.requireNonNullElse(JSON.obj2str(chunk), "{}"),
            error -> {
                String[] json = {null};
                PrincipalContextHolder.runWith(ctx, () -> json[0] = encodeStreamError(error));
                return json[0];
            },
            OpenAiChatServerConverter.sseDone()
        );
    }

    /**
     * 文本向量化：按请求 {@code model} 路由到启用中的 VECTOR 接入配置并调用厂商。
     * <p>
     * HTTP 入口仅转发到 {@link OpenAiCompatibleService#embed}，不做业务编排。
     * </p>
     *
     * @param request OpenAI 风格 embeddings 请求体
     * @return OpenAI 风格 embeddings 响应
     */
    @Override
    public EmbeddingsResponse embeddings(EmbeddingsRequest request) {
        return openAiCompatibleService.embed(request);
    }

    /**
     * 文档重排序：按请求 {@code model} 路由到启用中的 RERANK 接入配置并调用厂商。
     * <p>
     * HTTP 入口仅转发到 {@link OpenAiCompatibleService#rerank}，不做业务编排。
     * </p>
     *
     * @param request OpenAI 兼容风格 rerank 请求体
     * @return OpenAI 兼容风格 rerank 响应
     */
    @Override
    public RerankResponse rerank(RerankRequest request) {
        return openAiCompatibleService.rerank(request);
    }

    /**
     * 图片生成：按请求 {@code model} 路由到启用中的 IMAGE 接入配置并调用厂商。
     */
    @Override
    public ImageGenerationResponse imagesGenerations(ImageGenerationRequest request) {
        return openAiCompatibleService.generateImage(request);
    }

    /**
     * 视频生成提交：按请求 {@code model} 路由到启用中的 VIDEO 接入配置并提交任务。
     */
    @Override
    public VideoGenerationResponse createVideo(VideoGenerationRequest request) {
        return openAiCompatibleService.submitVideo(request);
    }

    /**
     * 视频生成查询：按厂商任务 ID 查本地任务与上游状态。
     */
    @Override
    public VideoGenerationResponse getVideo(String id) {
        return openAiCompatibleService.queryVideo(id);
    }

    /**
     * 语音识别：按 {@code model} 路由到启用中的 ASR 接入配置并调用厂商。
     */
    @Override
    public TranscriptionResponse transcriptions(MultipartFile file, @Nullable String model) {
        return openAiCompatibleService.transcribe(file, model);
    }

    /**
     * 流中途错误编码为 {@code {"error":{…}}}，本地化同错误渲染器。
     *
     * @param error 流错误
     * @return OpenAI 错误体 JSON
     */
    private String encodeStreamError(Throwable error) {
        BusinessException business = error instanceof BusinessException be ? be : new BusinessException(SystemErrorCode.REMOTE_SERVICE_ERROR, "upstream", error.getMessage());
        Result<Void> localized = exceptionProcessor.process(business, PrincipalContextHolder.getAcceptLanguage());
        OpenAiErrorBody body = OpenAiErrorBody.of(localized);
        if (business instanceof UpstreamException upstream && Strings.isNotBlank(upstream.getUpstreamCode())) {
            body = body.withCode(upstream.getUpstreamCode());
        }

        return Objects.requireNonNullElse(JSON.obj2str(body), "{\"error\":{}}");
    }
}
