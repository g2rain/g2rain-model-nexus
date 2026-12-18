package com.g2rain.model.nexus.protocol.gemini;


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
import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Google Gemini（GenAI）协议客户端（{@link ModelProtocol#GEMINI}）。
 * <p>
 * 使用 Google GenAI {@link Client} + Spring AI {@link GoogleGenAiChatModel}：
 * 模型名写入 {@link GoogleGenAiChatOptions}，鉴权与 HTTP（超时 / 可选 baseUrl）
 * 写入 {@link HttpOptions}。
 * <p>
 * 当前未接入 Embedding / Rerank；调用对应 create 方法会抛出业务异常。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Slf4j
@Component
public class GoogleGenAiModelClient implements ModelClient {

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 固定为 {@link ModelProtocol#GEMINI}，须与存库 {@code protocol} 一致，
     * 供注册表做 Map key 映射。
     * </p>
     *
     * @return {@link ModelProtocol#GEMINI}，不为 null
     */
    @Override
    public ModelProtocol protocol() {
        // 注册表 Map key，对应存库 protocol=GEMINI
        return ModelProtocol.GEMINI;
    }

    /**
     * 基于接入明细创建对话模型客户端。
     * <p>
     * {@link Client} 实现 {@link AutoCloseable}，{@code release} 直接关闭它。
     * </p>
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK callTimeout；流式为 {@link Duration#ZERO}
     * @return 模型句柄（含释放逻辑）
     */
    @Override
    public ClientHandle<ChatModel> createChatModel(ModelEndpoint endpoint, Duration timeout) {
        GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
            .model(endpoint.modelName())
            .build();

        Client.Builder clientBuilder = Client.builder().apiKey(endpoint.apiKey());
        HttpOptions.Builder httpOptions = HttpOptions.builder()
            .timeout(Math.toIntExact(timeout.toMillis()))
            .baseUrl(ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl()));
        clientBuilder.httpOptions(httpOptions.build());

        Client genAiClient = clientBuilder.build();
        ChatModel chatModel = GoogleGenAiChatModel.builder()
            .genAiClient(genAiClient)
            .options(options)
            .build();

        return new ClientHandle<>(chatModel, genAiClient);
    }

    /**
     * 组装本次 Gemini 对话 options：公共字段、maxOutputTokens、tools；extensions 丢弃并告警。
     *
     * @param endpoint 已启用的模型接入端点
     * @param request  本次 Chat Completions 请求
     * @return ChatOptions
     */
    @Override
    public ChatOptions chatOptions(ModelEndpoint endpoint, ChatCompletionRequest request) {
        // 本次请求的 options 会覆盖 ChatModel 的缺省 options，必须带上模型名，否则 SDK 用自己的缺省模型
        GoogleGenAiChatOptions.Builder builder = GoogleGenAiChatOptions.builder().model(endpoint.modelName());
        if (Objects.nonNull(request.getTemperature())) {
            builder.temperature(request.getTemperature());
        }
        if (Objects.nonNull(request.getTopP())) {
            builder.topP(request.getTopP());
        }
        if (Collections.isNotEmpty(request.getStop())) {
            builder.stopSequences(request.getStop());
        }
        Integer maxTokens = ModelProtocolSupport.resolveMaxTokens(request, endpoint);
        if (Objects.nonNull(maxTokens)) {
            builder.maxOutputTokens(maxTokens);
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
     * Gemini Embedding 尚未实现，固定抛出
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
     * Gemini Rerank 尚未实现，固定抛出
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
