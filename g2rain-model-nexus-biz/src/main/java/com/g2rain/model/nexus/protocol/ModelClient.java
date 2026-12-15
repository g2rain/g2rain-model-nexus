package com.g2rain.model.nexus.protocol;


import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingModel;

import java.time.Duration;

/**
 * 模型协议客户端策略接口。
 * <p>
 * 每种 {@link ModelProtocol} 对应一个实现类，负责把内部
 * {@link ModelEndpoint} 转成可调用的
 * {@link ChatModel} / {@link EmbeddingModel} / {@link RerankModel}。
 * <p>
 * 由 {@link ModelClientRegistry} 收集全部实现并按协议路由。
 *
 * @author alpha
 * @see ModelClientRegistry
 * @see com.g2rain.model.nexus.protocol.openai.OpenAiModelClient
 * @see com.g2rain.model.nexus.protocol.anthropic.AnthropicModelClient
 * @see com.g2rain.model.nexus.protocol.gemini.GoogleGenAiModelClient
 * @since 2026/8/1
 */
public interface ModelClient {

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 必须与存库字段 {@code protocol}（枚举 {@link ModelProtocol#name()}）一致，
     * 供注册表做 key 映射。
     *
     * @return 协议枚举，不为 null
     */
    ModelProtocol protocol();

    /**
     * 基于接入端点创建对话模型客户端。
     * <p>
     * options 只含 baseUrl、apiKey、model、超时；采样参数与思考开关不在此设置。
     * 非流式传 {@code callTimeout}，流式传 {@link Duration#ZERO}（由注册表决定）。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK {@code callTimeout}；流式为 {@link Duration#ZERO}
     * @return 模型句柄（含释放逻辑）
     */
    ClientHandle<ChatModel> createChatModel(ModelEndpoint endpoint, Duration timeout);

    /**
     * 按本次请求组装对话 options（采样参数、max_tokens、extensions、tools）。
     * <p>
     * 公共字段非空才设置；{@code max_tokens} 与 {@code extensions} 按端点默认值合并规则取值。
     *
     * @param endpoint 已启用的模型接入端点
     * @param request  本次 Chat Completions 请求
     * @return 可挂到 {@code Prompt} 的 options
     */
    ChatOptions chatOptions(ModelEndpoint endpoint, ChatCompletionRequest request);

    /**
     * 基于接入端点创建 Embedding 模型客户端。
     * <p>
     * 若当前协议不支持 Embedding，实现应抛出业务异常
     * （如 {@link com.g2rain.model.nexus.enums.NexusErrorCode#EMBEDDING_UNSUPPORTED}），
     * 而不是返回 null。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  SDK {@code callTimeout}（由注册表传入配置值）
     * @return 模型句柄（含释放逻辑）
     */
    ClientHandle<EmbeddingModel> createEmbeddingModel(ModelEndpoint endpoint, Duration timeout);

    /**
     * 基于接入端点创建 Rerank 模型客户端。
     * <p>
     * 若当前协议不支持 Rerank，实现应抛出业务异常
     * （如 {@link com.g2rain.model.nexus.enums.NexusErrorCode#RERANK_UNSUPPORTED}），
     * 而不是返回 null。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  请求超时（由注册表传入 {@code callTimeout}）
     * @return 模型句柄（含释放逻辑）
     */
    ClientHandle<RerankModel> createRerankModel(ModelEndpoint endpoint, Duration timeout);
}
