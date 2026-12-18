package com.g2rain.model.nexus.protocol.anthropic;


import com.anthropic.client.AnthropicClient;
import com.anthropic.client.AnthropicClientAsync;
import com.anthropic.models.messages.Model;
import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.utils.Collections;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ClientHandle;
import com.g2rain.model.nexus.protocol.ModelClient;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.ModelProtocolSupport;
import com.g2rain.model.nexus.protocol.RerankModel;
import com.g2rain.model.nexus.support.OpenAiChatServerConverter;
import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.AnthropicSetup;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Anthropic Messages 协议客户端（{@link ModelProtocol#ANTHROPIC}）。
 * <p>
 * 将接入明细中的 baseUrl / apiKey / modelName 映射为
 * {@link AnthropicChatOptions}，经 {@link AnthropicSetup} 创建同步与异步
 * {@link AnthropicClient}，再组装 Spring AI {@link AnthropicChatModel}。
 * <p>
 * 当前未接入 Embedding / Rerank；调用对应 create 方法会抛出业务异常。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Slf4j
@Component
public class AnthropicModelClient implements ModelClient {

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 固定为 {@link ModelProtocol#ANTHROPIC}，须与存库 {@code protocol} 一致，
     * 供注册表做 Map key 映射。
     * </p>
     *
     * @return {@link ModelProtocol#ANTHROPIC}，不为 null
     */
    @Override
    public ModelProtocol protocol() {
        // 注册表 Map key，对应存库 protocol=ANTHROPIC
        return ModelProtocol.ANTHROPIC;
    }

    /**
     * 基于接入明细创建对话模型客户端。
     * <p>
     * 显式创建同步与异步客户端都传给 builder（传入异步后流式才走异步客户端）；
     * {@code release} 关闭两者。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK callTimeout；流式为 {@link Duration#ZERO}
     * @return 模型句柄（含释放逻辑）
     */
    @Override
    public ClientHandle<ChatModel> createChatModel(ModelEndpoint endpoint, Duration timeout) {
        AnthropicChatOptions options = AnthropicChatOptions.builder()
            .baseUrl(ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl()))
            .apiKey(endpoint.apiKey())
            .model(Model.of(endpoint.modelName()))
            .timeout(timeout)
            .build();

        AnthropicClient client = AnthropicSetup.setupSyncClient(
            options.getBaseUrl(),
            options.getApiKey(),
            options.getTimeout(),
            options.getMaxRetries(),
            options.getProxy(),
            options.getCustomHeaders(),
            ObservationRegistry.NOOP,
            null
        );
        AnthropicClientAsync clientAsync = AnthropicSetup.setupAsyncClient(
            options.getBaseUrl(),
            options.getApiKey(),
            options.getTimeout(),
            options.getMaxRetries(),
            options.getProxy(),
            options.getCustomHeaders(),
            ObservationRegistry.NOOP,
            null
        );

        ChatModel chatModel = AnthropicChatModel.builder()
            .anthropicClient(client)
            .anthropicClientAsync(clientAsync)
            .options(options)
            .build();

        return new ClientHandle<>(chatModel, () -> {
            client.close();
            clientAsync.close();
        });
    }

    /**
     * 组装本次 Anthropic 对话 options：stop、max_tokens、tools；
     * temperature / top_p（API 已拒）与 extensions 丢弃并告警。
     *
     * @param endpoint 已启用的模型接入端点
     * @param request  本次 Chat Completions 请求
     * @return ChatOptions
     */
    @Override
    public ChatOptions chatOptions(ModelEndpoint endpoint, ChatCompletionRequest request) {
        // 本次请求的 options 会覆盖 ChatModel 的缺省 options，必须带上模型名，否则 SDK 用自己的缺省模型
        AnthropicChatOptions.Builder builder = AnthropicChatOptions.builder().model(Model.of(endpoint.modelName()));
        // Anthropic API 2026-10-21 起拒绝采样参数，Spring AI 已 @Deprecated
        if (Objects.nonNull(request.getTemperature()) || Objects.nonNull(request.getTopP())) {
            log.warn("上游协议 {} 不支持 temperature/top_p，已丢弃", protocol().name());
        }
        if (Collections.isNotEmpty(request.getStop())) {
            builder.stopSequences(request.getStop());
        }
        Integer maxTokens = ModelProtocolSupport.resolveMaxTokens(request, endpoint);
        if (Objects.nonNull(maxTokens)) {
            builder.maxTokens(maxTokens);
        }
        Map<String, Object> extensions = ModelProtocolSupport.mergeExtensions(request, endpoint);
        if (Collections.isNotEmpty(extensions)) {
            log.warn("上游协议 {} 不支持 extensions，已丢弃键: {}", protocol().name(), extensions.keySet());
        }
        List<ToolCallback> toolCallbacks = OpenAiChatServerConverter.toToolCallbacks(request.getTools());
        if (Collections.isNotEmpty(toolCallbacks)) {
            builder.toolCallbacks(toolCallbacks);
        }
        return builder.build();
    }

    /**
     * 基于接入明细创建 Embedding 模型客户端。
     * <p>
     * Anthropic 路径尚未接入 Embedding，固定抛出
     * {@link NexusErrorCode#EMBEDDING_UNSUPPORTED}，避免返回 null 导致 NPE。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  请求超时（本实现未使用）
     * @return 不会正常返回；始终抛业务异常
     * @throws BusinessException 协议不支持 Embedding
     */
    @Override
    public ClientHandle<EmbeddingModel> createEmbeddingModel(ModelEndpoint endpoint, Duration timeout) {
        throw new BusinessException(
            NexusErrorCode.EMBEDDING_UNSUPPORTED,
            protocol().name()
        );
    }

    /**
     * 基于接入明细创建 Rerank 模型客户端。
     * <p>
     * Anthropic 路径尚未接入 Rerank，固定抛出
     * {@link NexusErrorCode#RERANK_UNSUPPORTED}，避免返回 null 导致 NPE。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  请求超时（本实现未使用）
     * @return 不会正常返回；始终抛业务异常
     * @throws BusinessException 协议不支持 Rerank
     */
    @Override
    public ClientHandle<RerankModel> createRerankModel(ModelEndpoint endpoint, Duration timeout) {
        throw new BusinessException(
            NexusErrorCode.RERANK_UNSUPPORTED,
            protocol().name()
        );
    }
}
