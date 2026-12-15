package com.g2rain.model.nexus.protocol;


import com.g2rain.common.utils.Asserts;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * {@link ModelClient} 注册与路由中心，并缓存上游模型客户端。
 * <p>
 * Spring 启动时注入容器中全部 {@link ModelClient} Bean，按
 * {@link ModelClient#protocol()} 建立 {@code Map}；业务侧通过
 * {@link #chatModel} / {@link #embeddingModel} / {@link #rerankModel} 取缓存实例。
 * <p>
 * 若同一协议存在多个实现，后者覆盖前者（{@code (a, b) -> b}）。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Slf4j
@Component
@EnableConfigurationProperties(UpstreamProperties.class)
public class ModelClientRegistry {

    /**
     * 协议 -> 客户端实现；构造时一次性构建，运行期只读。
     */
    private final Map<ModelProtocol, ModelClient> clientsByProtocol;

    /**
     * 上游超时配置：非流式用 {@code callTimeout}，流式用 {@link Duration#ZERO}。
     */
    private final UpstreamProperties upstreamProperties;

    /**
     * 上游模型客户端缓存；淘汰时关闭 SDK 客户端。
     */
    private final Cache<CacheKey, ClientHandle<?>> cache;

    /**
     * 收集全部 {@link ModelClient} 并按协议建索引，同时初始化 Caffeine 缓存。
     *
     * @param clients            Spring 注入的全部协议客户端实现（OpenAI / Anthropic / Gemini 等）
     * @param upstreamProperties 上游超时与缓存配置
     */
    public ModelClientRegistry(List<ModelClient> clients, UpstreamProperties upstreamProperties) {
        this.clientsByProtocol = clients.stream().collect(Collectors.toMap(
            ModelClient::protocol, Function.identity(), (_, b) -> b)
        );
        this.upstreamProperties = upstreamProperties;
        UpstreamProperties.Cache cacheCfg = upstreamProperties.getCache();
        this.cache = Caffeine.newBuilder()
            .maximumSize(cacheCfg.getMaxSize())
            .expireAfterAccess(cacheCfg.getExpireAfterAccess())
            // 同步执行淘汰回调，保证 release 在触发淘汰的线程上完成
            .executor(Runnable::run)
            .removalListener((CacheKey key, ClientHandle<?> handle, RemovalCause cause) -> {
                try {
                    handle.release().close();
                } catch (Exception ex) {
                    log.warn("上游客户端释放失败, catalogId={}, version={}, modelType={}, streaming={}, cause={}",
                        key.catalogId(), key.version(), key.modelType(), key.streaming(), cause, ex);
                }
            })
            .build();
    }

    /**
     * 获取对话模型（按流式 / 非流式分开缓存）。
     *
     * @param endpoint  接入端点
     * @param streaming {@code true} 为流式（SDK 超时 {@link Duration#ZERO}）
     * @return 缓存中的 ChatModel
     */
    public ChatModel chatModel(ModelEndpoint endpoint, boolean streaming) {
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.LLM, streaming);
        Duration timeout = streaming ? Duration.ZERO : upstreamProperties.getCallTimeout();
        return cached(key, () -> require(endpoint.protocol()).createChatModel(endpoint, timeout));
    }

    /**
     * 获取 Embedding 模型（按 catalogId + version 缓存）。
     *
     * @param endpoint 接入端点
     * @return 缓存中的 EmbeddingModel
     */
    public EmbeddingModel embeddingModel(ModelEndpoint endpoint) {
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.VECTOR, false);
        Duration timeout = upstreamProperties.getCallTimeout();
        return cached(key, () -> require(endpoint.protocol()).createEmbeddingModel(endpoint, timeout));
    }

    /**
     * 获取 Rerank 模型（按 catalogId + version 缓存）。
     *
     * @param endpoint 接入端点
     * @return 缓存中的 RerankModel
     */
    public RerankModel rerankModel(ModelEndpoint endpoint) {
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.RERANK, false);
        Duration timeout = upstreamProperties.getCallTimeout();
        return cached(key, () -> require(endpoint.protocol()).createRerankModel(endpoint, timeout));
    }

    /**
     * 按缓存键取模型；未命中时由 {@code creator} 创建并放入缓存。
     */
    @SuppressWarnings("unchecked")
    private <T> T cached(CacheKey key, Supplier<ClientHandle<T>> creator) {
        ClientHandle<T> handle = (ClientHandle<T>) cache.get(key, _ -> creator.get());
        return handle.model();
    }

    /**
     * 按协议名获取客户端；协议无法识别或未注册实现时抛业务异常。
     *
     * @param protocol 存库协议字符串（与 {@link ModelProtocol#name()} 忽略大小写匹配）
     * @return 对应协议的 {@link ModelClient}，不为 null
     */
    public ModelClient require(String protocol) {
        // 第一步：把存库字符串解析成枚举（忽略大小写）；解析失败得到 null
        ModelProtocol modelProtocol = ModelProtocol.nameOf(protocol);
        // 无法识别的协议名（如拼写错误、未定义枚举）：直接业务失败
        Asserts.notNull(modelProtocol, NexusErrorCode.PROTOCOL_UNSUPPORTED, protocol);

        // 第二步：用枚举从注册表取实现
        ModelClient client = clientsByProtocol.get(modelProtocol);
        // 枚举存在但启动时没有对应 @Component 实现：同样按不支持处理
        Asserts.notNull(client, NexusErrorCode.PROTOCOL_UNSUPPORTED, protocol);

        // 第三步：返回可用客户端
        return client;
    }

    /**
     * 供测试触发缓存维护（淘汰后执行 removalListener）。
     */
    void cleanUp() {
        cache.cleanUp();
    }

    /**
     * 缓存键：目录 ID + 版本 + 模型类型 + 是否流式。
     */
    private record CacheKey(long catalogId, int version, ModelType modelType, boolean streaming) {
    }
}
