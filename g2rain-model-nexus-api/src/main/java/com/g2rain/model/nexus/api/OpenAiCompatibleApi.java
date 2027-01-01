package com.g2rain.model.nexus.api;


import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.EmbeddingsRequest;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.RerankRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
import com.g2rain.model.nexus.vo.EmbeddingsResponse;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.RerankResponse;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * OpenAI 兼容 HTTP API 契约。
 * <p>
 * 对外暴露与 OpenAI 相近的路径语义：
 * <ul>
 *   <li>{@code POST /chat/completions}：对话补全（JSON 或 SSE）</li>
 *   <li>{@code POST /embeddings}：文本向量化</li>
 *   <li>{@code POST /rerank}：文档重排序</li>
 *   <li>{@code POST /images/generations}：图片生成</li>
 *   <li>{@code POST /videos}：视频生成提交</li>
 *   <li>{@code GET /videos/{id}}：视频生成查询</li>
 *   <li>{@code POST /audio/transcriptions}：语音识别</li>
 * </ul>
 * 具体路径前缀（如 {@code /v1}）由实现侧 Controller 声明；
 * 本接口只约定方法映射与入参/出参类型。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Tag(name = "OpenAI Compatible", description = "OpenAI 兼容模型调用接口")
public interface OpenAiCompatibleApi {

    /**
     * 对话补全：按请求 {@code model} 路由到启用中的 LLM 接入配置并调用厂商。
     * <p>
     * {@code stream=false}（或缺省）返回 {@link ChatCompletionResponse}；
     * {@code stream=true} 返回 {@code text/event-stream}。
     *
     * @param request OpenAI 风格 chat.completions 请求体
     * @return JSON 响应或 SSE 发射器
     */
    @PostExchange("/chat/completions")
    @Operation(summary = "Chat Completions", description = "根据 model 路由厂商对话模型；stream=true 时返回 SSE")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "成功", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ChatCompletionResponse.class)),
            @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE)
        })
    })
    Object chatCompletions(@RequestBody @Validated ChatCompletionRequest request);

    /**
     * 文本向量化：按请求 {@code model} 路由到启用中的 VECTOR 接入配置并调用厂商。
     *
     * @param request OpenAI 风格 embeddings 请求体
     * @return OpenAI 风格 embeddings 响应
     */
    @PostExchange("/embeddings")
    @Operation(summary = "Embeddings", description = "根据 model 路由厂商 embedding 模型")
    EmbeddingsResponse embeddings(@RequestBody @Validated EmbeddingsRequest request);

    /**
     * 文档重排序：按请求 {@code model} 路由到启用中的 RERANK 接入配置并调用厂商。
     *
     * @param request OpenAI 兼容风格 rerank 请求体
     * @return OpenAI 兼容风格 rerank 响应
     */
    @PostExchange("/rerank")
    @Operation(summary = "Rerank", description = "根据 model 路由厂商 rerank 模型")
    RerankResponse rerank(@RequestBody @Validated RerankRequest request);

    /**
     * 图片生成：按请求 {@code model} 路由到启用中的 IMAGE 接入配置并调用厂商。
     *
     * @param request OpenAI 风格 images/generations 请求体
     * @return OpenAI 风格图片生成响应
     */
    @PostExchange("/images/generations")
    @Operation(summary = "Image Generations", description = "根据 model 路由厂商图片生成模型")
    ImageGenerationResponse imagesGenerations(@RequestBody @Validated ImageGenerationRequest request);

    /**
     * 视频生成提交：按请求 {@code model} 路由到启用中的 VIDEO 接入配置并提交任务。
     *
     * @param request OpenAI 风格 videos 请求体
     * @return 含厂商任务 ID 与状态的响应
     */
    @PostExchange("/videos")
    @Operation(summary = "Create Video", description = "根据 model 提交厂商视频生成任务")
    VideoGenerationResponse createVideo(@RequestBody @Validated VideoGenerationRequest request);

    /**
     * 视频生成查询：按厂商任务 ID 查本地任务与上游状态。
     *
     * @param id 厂商任务 ID
     * @return 最新状态（完成时含下载地址）
     */
    @GetExchange("/videos/{id}")
    @Operation(summary = "Get Video", description = "按厂商任务 ID 查询视频生成状态")
    VideoGenerationResponse getVideo(@PathVariable("id") String id);

    /**
     * 语音识别：按 {@code model} 路由到启用中的 ASR 接入配置，整段音频同步返回文本。
     *
     * @param file  音频文件
     * @param model 模型标识；为空时用默认配置
     * @return OpenAI 风格语音识别响应
     */
    @PostExchange(value = "/audio/transcriptions", contentType = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Audio Transcriptions", description = "根据 model 路由厂商语音识别模型")
    TranscriptionResponse transcriptions(@RequestPart("file") MultipartFile file,
                                         @Nullable @RequestParam(value = "model", required = false) String model);
}
