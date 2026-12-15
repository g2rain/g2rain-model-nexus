package com.g2rain.model.nexus.api;


import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.EmbeddingsRequest;
import com.g2rain.model.nexus.dto.RerankRequest;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
import com.g2rain.model.nexus.vo.EmbeddingsResponse;
import com.g2rain.model.nexus.vo.RerankResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.PostExchange;

/**
 * OpenAI 兼容 HTTP API 契约。
 * <p>
 * 对外暴露与 OpenAI 相近的路径语义：
 * <ul>
 *   <li>{@code POST /chat/completions}：对话补全（JSON 或 SSE）</li>
 *   <li>{@code POST /embeddings}：文本向量化</li>
 *   <li>{@code POST /rerank}：文档重排序</li>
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
}
