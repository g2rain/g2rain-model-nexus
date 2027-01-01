package com.g2rain.model.nexus.protocol;


import com.g2rain.common.utils.Asserts;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * {@link ModelClient} / {@link ImageGenerator} / {@link VideoGenerator} / {@link AudioTranscriber} 注册与路由中心，并缓存上游客户端。
 * <p>
 * Spring 启动时注入容器中全部实现，按协议建立 {@code Map}；业务侧通过
 * {@link #chatModel} / {@link #embeddingModel} / {@link #rerankModel} /
 * {@link #generateImage} / {@link #submitVideo} / {@link #queryVideo} / {@link #transcribe} 取缓存实例并调用。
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
     * 协议 -> 对话/向量/重排客户端实现；构造时一次性构建，运行期只读。
     */
    private final Map<ModelProtocol, ModelClient> clientsByProtocol;

    /**
     * 协议 -> 图片生成器。
     */
    private final Map<ModelProtocol, ImageGenerator<?>> imageGeneratorsByProtocol;

    /**
     * 协议 -> 视频生成器。
     */
    private final Map<ModelProtocol, VideoGenerator<?>> videoGeneratorsByProtocol;

    /**
     * 协议 -> 语音识别器。
     */
    private final Map<ModelProtocol, AudioTranscriber<?>> audioTranscribersByProtocol;

    /**
     * 上游超时配置：非流式用 {@code callTimeout}，流式用 {@link Duration#ZERO}。
     */
    private final UpstreamProperties upstreamProperties;

    /**
     * 上游模型客户端缓存；淘汰时关闭 SDK 客户端。
     */
    private final Cache<CacheKey, ClientHandle<?>> cache;

    /**
     * 收集全部协议客户端与媒体生成器并按协议建索引，同时初始化 Caffeine 缓存。
     *
     * @param clients            Spring 注入的全部协议客户端实现
     * @param imageGenerators    Spring 注入的全部图片生成器
     * @param videoGenerators    Spring 注入的全部视频生成器
     * @param audioTranscribers  Spring 注入的全部语音识别器
     * @param upstreamProperties 上游超时与缓存配置
     */
    public ModelClientRegistry(List<ModelClient> clients,
                               List<ImageGenerator<?>> imageGenerators,
                               List<VideoGenerator<?>> videoGenerators,
                               List<AudioTranscriber<?>> audioTranscribers,
                               UpstreamProperties upstreamProperties) {
        this.clientsByProtocol = clients.stream().collect(Collectors.toMap(
            ModelClient::protocol, Function.identity(), (_, b) -> b)
        );
        Map<ModelProtocol, ImageGenerator<?>> imageByProtocol = new HashMap<>();
        for (ImageGenerator<?> generator : imageGenerators) {
            imageByProtocol.put(generator.protocol(), generator);
        }
        this.imageGeneratorsByProtocol = imageByProtocol;
        Map<ModelProtocol, VideoGenerator<?>> videoByProtocol = new HashMap<>();
        for (VideoGenerator<?> generator : videoGenerators) {
            videoByProtocol.put(generator.protocol(), generator);
        }
        this.videoGeneratorsByProtocol = videoByProtocol;
        Map<ModelProtocol, AudioTranscriber<?>> audioByProtocol = new HashMap<>();
        for (AudioTranscriber<?> transcriber : audioTranscribers) {
            audioByProtocol.put(transcriber.protocol(), transcriber);
        }
        this.audioTranscribersByProtocol = audioByProtocol;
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
     * 按端点协议生成图片。
     *
     * @param endpoint 接入端点
     * @param request  图片生成请求
     * @return 图片生成响应
     */
    public ImageGenerationResponse generateImage(ModelEndpoint endpoint, ImageGenerationRequest request) {
        return generateImage(requireImageGenerator(endpoint.protocol()), endpoint, request);
    }

    /**
     * 按端点协议提交视频生成任务。
     *
     * @param endpoint 接入端点
     * @param request  视频生成请求
     * @return 含厂商任务 ID 与状态的响应
     */
    public VideoGenerationResponse submitVideo(ModelEndpoint endpoint, VideoGenerationRequest request) {
        return submitVideo(requireVideoGenerator(endpoint.protocol()), endpoint, request);
    }

    /**
     * 按端点协议查询视频生成任务。
     *
     * @param endpoint 接入端点
     * @param taskId   厂商任务 ID
     * @return 最新状态响应
     */
    public VideoGenerationResponse queryVideo(ModelEndpoint endpoint, String taskId) {
        return queryVideo(requireVideoGenerator(endpoint.protocol()), endpoint, taskId);
    }

    /**
     * 按端点协议识别一段音频。
     *
     * @param endpoint 接入端点
     * @param audio    音频文件内容
     * @return 识别响应
     */
    public TranscriptionResponse transcribe(ModelEndpoint endpoint, byte[] audio) {
        return transcribe(requireAudioTranscriber(endpoint.protocol()), endpoint, audio);
    }

    /**
     * 用具体客户端类型 {@code C} 生成图片，避免原始类型。
     */
    private <C> ImageGenerationResponse generateImage(ImageGenerator<C> generator,
                                                      ModelEndpoint endpoint,
                                                      ImageGenerationRequest request) {
        Duration timeout = upstreamProperties.getCallTimeout();
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.IMAGE, false);
        C client = cached(key, () -> generator.createClient(endpoint, timeout));
        return generator.generate(client, endpoint, request);
    }

    /**
     * 用具体客户端类型 {@code C} 提交视频任务，避免原始类型。
     */
    private <C> VideoGenerationResponse submitVideo(VideoGenerator<C> generator,
                                                    ModelEndpoint endpoint,
                                                    VideoGenerationRequest request) {
        Duration timeout = upstreamProperties.getCallTimeout();
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.VIDEO, false);
        C client = cached(key, () -> generator.createClient(endpoint, timeout));
        return generator.submit(client, endpoint, request);
    }

    /**
     * 用具体客户端类型 {@code C} 查询视频任务，避免原始类型。
     */
    private <C> VideoGenerationResponse queryVideo(VideoGenerator<C> generator,
                                                   ModelEndpoint endpoint,
                                                   String taskId) {
        Duration timeout = upstreamProperties.getCallTimeout();
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.VIDEO, false);
        C client = cached(key, () -> generator.createClient(endpoint, timeout));
        return generator.query(client, endpoint, taskId);
    }

    /**
     * 用具体客户端类型 {@code C} 识别音频，避免原始类型。用户在等结果，超时单独配置。
     */
    private <C> TranscriptionResponse transcribe(AudioTranscriber<C> transcriber,
                                                 ModelEndpoint endpoint, byte[] audio) {
        Duration timeout = upstreamProperties.getTranscriptionTimeout();
        CacheKey key = new CacheKey(endpoint.catalogId(), endpoint.version(), ModelType.ASR, false);
        C client = cached(key, () -> transcriber.createClient(endpoint, timeout));
        return transcriber.transcribe(client, endpoint, audio);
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
     * 按协议取图片生成器；未注册时抛 {@link NexusErrorCode#IMAGE_UNSUPPORTED}。
     */
    private ImageGenerator<?> requireImageGenerator(String protocol) {
        ModelProtocol modelProtocol = ModelProtocol.nameOf(protocol);
        Asserts.notNull(modelProtocol, NexusErrorCode.IMAGE_UNSUPPORTED, protocol);
        ImageGenerator<?> generator = imageGeneratorsByProtocol.get(modelProtocol);
        Asserts.notNull(generator, NexusErrorCode.IMAGE_UNSUPPORTED, protocol);
        return generator;
    }

    /**
     * 按协议取视频生成器；未注册时抛 {@link NexusErrorCode#VIDEO_UNSUPPORTED}。
     */
    private VideoGenerator<?> requireVideoGenerator(String protocol) {
        ModelProtocol modelProtocol = ModelProtocol.nameOf(protocol);
        Asserts.notNull(modelProtocol, NexusErrorCode.VIDEO_UNSUPPORTED, protocol);
        VideoGenerator<?> generator = videoGeneratorsByProtocol.get(modelProtocol);
        Asserts.notNull(generator, NexusErrorCode.VIDEO_UNSUPPORTED, protocol);
        return generator;
    }

    /**
     * 按协议取语音识别器；未注册时抛 {@link NexusErrorCode#ASR_UNSUPPORTED}。
     */
    private AudioTranscriber<?> requireAudioTranscriber(String protocol) {
        ModelProtocol modelProtocol = ModelProtocol.nameOf(protocol);
        Asserts.notNull(modelProtocol, NexusErrorCode.ASR_UNSUPPORTED, protocol);
        AudioTranscriber<?> transcriber = audioTranscribersByProtocol.get(modelProtocol);
        Asserts.notNull(transcriber, NexusErrorCode.ASR_UNSUPPORTED, protocol);
        return transcriber;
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
