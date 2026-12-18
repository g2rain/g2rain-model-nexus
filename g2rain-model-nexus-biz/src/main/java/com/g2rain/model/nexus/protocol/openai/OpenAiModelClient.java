package com.g2rain.model.nexus.protocol.openai;


import com.g2rain.common.utils.Collections;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.protocol.ClientHandle;
import com.g2rain.model.nexus.protocol.ModelClient;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.ModelProtocolSupport;
import com.g2rain.model.nexus.protocol.RerankModel;
import com.g2rain.model.nexus.support.OpenAiChatServerConverter;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.openai.setup.OpenAiSetup;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * OpenAI 兼容协议客户端（{@link ModelProtocol#OPENAI}）。
 * <p>
 * 同时支持官方 OpenAI 以及 DeepSeek 等 OpenAI API 兼容网关：
 * 只要提供正确的 {@code baseUrl} / {@code apiKey} / {@code modelName} 即可。
 * <p>
 * Chat / Embedding 基于 Spring AI OpenAI 适配与官方 Java SDK；
 * Rerank 因 SDK 无官方接口，走兼容网关 HTTP {@code POST /rerank}。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Component
public class OpenAiModelClient implements ModelClient {

    /**
     * 给官方 SDK 的 OkHttp 客户端挂上报文轨迹拦截器。
     */
    private static final OpenAiHttpClientBuilderCustomizer TRACE = builder -> builder.interceptor(UpstreamTrace.INSTANCE);

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 固定为 {@link ModelProtocol#OPENAI}，须与存库 {@code protocol} 一致，
     * 供 {@link ModelClientRegistry} 做 Map key 映射。
     * </p>
     *
     * @return {@link ModelProtocol#OPENAI}，不为 null
     */
    @Override
    public ModelProtocol protocol() {
        // 注册表用该返回值作为 Map key，必须与存库 protocol=OPENAI 对齐
        return ModelProtocol.OPENAI;
    }

    /**
     * 基于接入明细创建对话模型客户端。
     * <p>
     * 显式创建同步与异步 {@link OpenAIClient}（均挂 {@link UpstreamTrace}）交给 builder，
     * 避免 Spring AI 再自建异步客户端；{@code release} 关闭两者。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK callTimeout；流式为 {@link Duration#ZERO}
     * @return 模型句柄（含释放逻辑）
     */
    @Override
    public ClientHandle<ChatModel> createChatModel(ModelEndpoint endpoint, Duration timeout) {
        OpenAiChatOptions options = OpenAiChatOptions.builder()
            .baseUrl(ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl()))
            .apiKey(endpoint.apiKey())
            .model(endpoint.modelName())
            .timeout(timeout)
            .build();

        OpenAIClient client = OpenAiSetup.setupSyncClient(
            options.getBaseUrl(),
            options.getApiKey(),
            options.getCredential(),
            options.getMicrosoftDeploymentName(),
            options.getMicrosoftFoundryServiceVersion(),
            options.getOrganizationId(),
            options.isMicrosoftFoundry(),
            options.isGitHubModels(),
            endpoint.modelName(),
            timeout,
            options.getMaxRetries(),
            options.getProxy(),
            options.getCustomHeaders(),
            ObservationRegistry.NOOP,
            null,
            List.of(TRACE)
        );
        OpenAIClientAsync clientAsync = OpenAiSetup.setupAsyncClient(
            options.getBaseUrl(),
            options.getApiKey(),
            options.getCredential(),
            options.getMicrosoftDeploymentName(),
            options.getMicrosoftFoundryServiceVersion(),
            options.getOrganizationId(),
            options.isMicrosoftFoundry(),
            options.isGitHubModels(),
            endpoint.modelName(),
            timeout,
            options.getMaxRetries(),
            options.getProxy(),
            options.getCustomHeaders(),
            ObservationRegistry.NOOP,
            null,
            List.of(TRACE)
        );

        ChatModel chatModel = OpenAiChatModel.builder()
            .openAiClient(client)
            .openAiClientAsync(clientAsync)
            .options(options)
            .build();

        // SDK 有意不实现 AutoCloseable，用 lambda 包装 close()
        return new ClientHandle<>(chatModel, () -> {
            client.close();
            clientAsync.close();
        });
    }

    /**
     * 组装本次 OpenAI 对话 options：公共字段、max_tokens、extraBody、tools。
     *
     * @param endpoint 已启用的模型接入端点
     * @param request  本次 Chat Completions 请求
     * @return ChatOptions
     */
    @Override
    public ChatOptions chatOptions(ModelEndpoint endpoint, ChatCompletionRequest request) {
        // 本次请求的 options 会覆盖 ChatModel 的缺省 options，必须带上模型名，否则 SDK 用自己的缺省模型
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder().model(endpoint.modelName());
        if (Objects.nonNull(request.getTemperature())) {
            builder.temperature(request.getTemperature());
        }
        if (Objects.nonNull(request.getTopP())) {
            builder.topP(request.getTopP());
        }
        if (Collections.isNotEmpty(request.getStop())) {
            builder.stop(request.getStop());
        }
        Integer maxTokens = ModelProtocolSupport.resolveMaxTokens(request, endpoint);
        if (Objects.nonNull(maxTokens)) {
            builder.maxTokens(maxTokens);
        }
        Map<String, Object> extensions = ModelProtocolSupport.mergeExtensions(request, endpoint);
        if (Collections.isNotEmpty(extensions)) {
            builder.extraBody(extensions);
        }
        List<ToolCallback> toolCallbacks = OpenAiChatServerConverter.toToolCallbacks(request.getTools());
        if (Collections.isNotEmpty(toolCallbacks)) {
            builder.toolCallbacks(toolCallbacks);
        }
        // 上游一律开 streamUsage，供 MessageAggregator 记用量；是否回给客户端另看 include_usage
        builder.streamUsage(true);
        return builder.build();
    }

    /**
     * 基于接入明细创建 Embedding 模型客户端。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK callTimeout（由注册表传入）
     * @return 模型句柄（含释放逻辑）
     */
    @Override
    public ClientHandle<EmbeddingModel> createEmbeddingModel(ModelEndpoint endpoint, Duration timeout) {
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
            .baseUrl(ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl()))
            .apiKey(endpoint.apiKey())
            .model(endpoint.modelName())
            .timeout(timeout)
            .build();

        OpenAIClient client = OpenAiSetup.setupSyncClient(
            options.getBaseUrl(),
            options.getApiKey(),
            options.getCredential(),
            options.getMicrosoftDeploymentName(),
            options.getMicrosoftFoundryServiceVersion(),
            options.getOrganizationId(),
            options.isMicrosoftFoundry(),
            options.isGitHubModels(),
            endpoint.modelName(),
            timeout,
            options.getMaxRetries(),
            options.getProxy(),
            options.getCustomHeaders(),
            ObservationRegistry.NOOP,
            null,
            List.of(TRACE)
        );

        EmbeddingModel embeddingModel = OpenAiEmbeddingModel.builder()
            .openAiClient(client)
            .options(options)
            .build();

        return new ClientHandle<>(embeddingModel, client::close);
    }

    /**
     * 基于接入明细创建 Rerank 模型客户端。
     * <p>
     * RestClient 无需关闭，{@code release} 为空操作。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  请求超时（由注册表传入 callTimeout）
     * @return 模型句柄（含释放逻辑）
     */
    @Override
    public ClientHandle<RerankModel> createRerankModel(ModelEndpoint endpoint, Duration timeout) {
        RerankModel rerankModel = new OpenAiRerankModel(
            ModelProtocolSupport.createBearerRestClient(
                ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl()),
                endpoint.apiKey(),
                timeout
            ),
            endpoint.modelName()
        );
        return new ClientHandle<>(rerankModel, () -> {
        });
    }
}
