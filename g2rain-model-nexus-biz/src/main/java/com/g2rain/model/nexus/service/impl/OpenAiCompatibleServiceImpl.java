package com.g2rain.model.nexus.service.impl;


import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.utils.Asserts;
import com.g2rain.common.utils.Collections;
import com.g2rain.common.utils.Strings;
import com.g2rain.common.web.PrincipalContext;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.common.utils.Moments;
import com.g2rain.model.nexus.config.UpstreamProperties;
import com.g2rain.model.nexus.converter.ModelUsageRecordConverter;
import com.g2rain.model.nexus.dao.VideoTaskDao;
import com.g2rain.model.nexus.dao.po.VideoTaskPo;
import com.g2rain.model.nexus.dto.ChatCompletionRequest;
import com.g2rain.model.nexus.dto.EmbeddingsRequest;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.ModelServiceProfileSelectDto;
import com.g2rain.model.nexus.dto.ModelUsageRecordDto;
import com.g2rain.model.nexus.dto.RerankRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.dto.VideoTaskAddDto;
import com.g2rain.model.nexus.dto.VideoTaskSelectDto;
import com.g2rain.model.nexus.enums.ModelCapability;
import com.g2rain.model.nexus.enums.ModelStatus;
import com.g2rain.model.nexus.enums.ModelType;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.ModelClientRegistry;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.RerankCallResult;
import com.g2rain.model.nexus.protocol.RerankModel;
import com.g2rain.model.nexus.protocol.UpstreamException;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.schema.ContentPart;
import com.g2rain.model.nexus.schema.EmbeddingData;
import com.g2rain.model.nexus.schema.EmbeddingUsage;
import com.g2rain.model.nexus.service.ModelServiceProfileService;
import com.g2rain.model.nexus.service.ModelUsageRecordService;
import com.g2rain.model.nexus.service.OpenAiCompatibleService;
import com.g2rain.model.nexus.service.VideoTaskService;
import com.g2rain.model.nexus.support.OpenAiChatServerConverter;
import com.g2rain.model.nexus.support.OpenAiRerankConverter;
import com.g2rain.model.nexus.support.SupportConstants;
import com.g2rain.model.nexus.vo.ChatCompletionResponse;
import com.g2rain.model.nexus.vo.EmbeddingsResponse;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.RerankResponse;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import com.g2rain.model.nexus.vo.VideoTaskVo;
import org.springframework.ai.chat.metadata.DefaultUsage;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.MessageAggregator;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * {@link OpenAiCompatibleService} 的默认实现。
 * <p>
 * 职责：
 * <ul>
 *   <li>按 model 名称解析启用中的 {@link ModelEndpoint}</li>
 *   <li>通过 {@link ModelClientRegistry} 取缓存的上游模型客户端</li>
 *   <li>调用 Chat / Embedding / Rerank，并转换为 OpenAI 兼容响应</li>
 *   <li>尽力写入用量记录（失败只打日志，不影响主流程）</li>
 * </ul>
 *
 * @author alpha
 * @see OpenAiCompatibleService
 * @since 2026/8/1
 */
@Slf4j
@Service(value = "openAiCompatibleServiceImpl")
public class OpenAiCompatibleServiceImpl implements OpenAiCompatibleService {

    /**
     * 模型服务明细查询：按 modelName / 类型 / 状态解析启用配置。
     */
    @Resource(name = "modelServiceProfileServiceImpl")
    private ModelServiceProfileService modelServiceProfileService;

    /**
     * 用量记录服务，将每次调用的 token 用量落库。
     */
    @Resource(name = "modelUsageRecordServiceImpl")
    private ModelUsageRecordService modelUsageRecordService;

    /**
     * 视频生成任务服务。
     */
    @Resource(name = "videoTaskServiceImpl")
    private VideoTaskService videoTaskService;

    /**
     * 视频生成任务 DAO（条件更新 completed）。
     */
    @Resource(name = "videoTaskDao")
    private VideoTaskDao videoTaskDao;

    /**
     * 协议客户端注册表，按 {@code protocol} 路由到 OpenAI / Anthropic / Gemini 等实现。
     */
    @Resource
    private ModelClientRegistry modelClientRegistry;

    /**
     * 上游超时：流式首块 / 块间隔。
     */
    @Resource
    private UpstreamProperties upstreamProperties;

    /**
     * 执行对话补全。
     * <p>
     * 主流程：解析 ACTIVE 的 LLM 明细 → 按协议创建 ChatModel → messages/tools 转 Prompt →
     * 同步 call → 尽力落库用量 → 转 OpenAI chat.completion 响应 VO。
     * 厂商 SDK / 网络异常收敛为远程服务错误；已知业务异常原样上抛。
     * </p>
     *
     * @param request OpenAI 风格 chat.completions 请求
     * @return OpenAI 风格 chat.completion 响应
     */
    @Override
    public ChatCompletionResponse chat(ChatCompletionRequest request) {
        // 1. 按 model / 能力请求头找到启用中的接入配置（含 baseUrl / apiKey / protocol 等）
        ModelEndpoint endpoint = requireActiveEndpoint(ModelType.LLM, request.getModel());
        writeModelCapabilityHeaders(endpoint);
        validateInputSupport(endpoint, request.getMessages());

        // 2. 从注册表缓存取非流式 ChatModel，并按请求组装 options
        ChatModel chatModel = modelClientRegistry.chatModel(endpoint, false);
        ChatOptions options = modelClientRegistry.require(endpoint.protocol()).chatOptions(endpoint, request);

        try {
            // 3. OpenAI messages -> Spring AI Message 列表，挂上本次 options
            List<Message> messages = OpenAiChatServerConverter
                .toPrompt(request.getMessages())
                .getInstructions();

            Prompt prompt = new Prompt(messages, options);

            // 4. 同步调用大模型
            ChatResponse chatResponse = chatModel.call(prompt);

            // 5. 记录本次 prompt/completion token 用量（失败不影响返回）
            recordUsage(endpoint, chatResponse.getMetadata().getUsage(), 0);

            // 6. Spring AI 响应 -> OpenAI chat.completion 形态 VO
            return OpenAiChatServerConverter.fromChatResponse(
                chatResponse, request.getModel()
            );
        } catch (BusinessException ex) {
            // 已知业务异常（如协议不支持）直接向上抛
            throw ex;
        } catch (Exception ex) {
            log.error("模型调用失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 执行流式对话补全。
     * <p>
     * 端点解析、取流式模型、组装 options 在开流前同步完成；失败直接抛出走正常错误渲染。
     * {@code Flux.timeout} 管首块与块间隔；完成时经 {@link MessageAggregator} 记用量，取消或出错不记。
     * </p>
     *
     * @param request OpenAI 风格 chat.completions 请求
     * @return Spring AI 流式块
     */
    @Override
    public Flux<ChatResponse> stream(ChatCompletionRequest request) {
        // 1. 开流前同步：解析端点、写能力头、输入校验、取流式模型、组装 options（失败直接抛）
        ModelEndpoint endpoint = requireActiveEndpoint(ModelType.LLM, request.getModel());
        writeModelCapabilityHeaders(endpoint);
        validateInputSupport(endpoint, request.getMessages());
        ChatModel chatModel = modelClientRegistry.chatModel(endpoint, true);
        ChatOptions options = modelClientRegistry.require(endpoint.protocol()).chatOptions(endpoint, request);
        List<Message> messages = OpenAiChatServerConverter.toPrompt(request.getMessages()).getInstructions();
        Prompt prompt = new Prompt(messages, options);
        // 请求线程上的租户上下文；聚合回调可能在其它线程，需显式带回
        PrincipalContext ctx = PrincipalContextHolder.get();

        // 2. 开流：首块 / 块间隔超时；超时与其它上游异常映射为业务异常
        Flux<ChatResponse> upstream = chatModel.stream(prompt)
            .timeout(
                Mono.delay(upstreamProperties.getStreamFirstTimeout()),
                _ -> Mono.delay(upstreamProperties.getStreamIdleTimeout())
            )
            .onErrorMap(ex -> !(ex instanceof BusinessException), ex -> {
                log.error("模型流式调用失败, model={}", endpoint.modelName(), ex);
                return remoteFailure(endpoint, ex);
            });

        // 3. 聚合完整回复；仅正常完成时落库用量（取消 / 出错不进 doOnComplete）
        return new MessageAggregator().aggregate(upstream, aggregated ->
            PrincipalContextHolder.runWith(ctx, () ->
                recordUsage(endpoint, aggregated.getMetadata().getUsage(), 0)
            )
        );
    }

    /**
     * 执行文本向量化。
     * <p>
     * 主流程：解析 ACTIVE 的 VECTOR 明细 → 创建 EmbeddingModel → 归一 input →
     * 同步 call → 尽力落库用量 → 组装 OpenAI embeddings 响应。
     * 不支持 Embedding 的协议会在创建阶段抛业务异常。
     * </p>
     *
     * @param request OpenAI 风格 embeddings 请求
     * @return OpenAI 风格 embeddings 响应
     */
    @Override
    public EmbeddingsResponse embed(EmbeddingsRequest request) {
        // 1. 解析启用配置并创建 EmbeddingModel（不支持 Embedding 的协议会在创建阶段抛错）
        ModelEndpoint endpoint = requireActiveEndpoint(
            ModelType.VECTOR, request.getModel()
        );

        EmbeddingModel embeddingModel = modelClientRegistry.embeddingModel(endpoint);

        try {
            // 2. 归一化 input（兼容 string / string[]），并按需附加 dimensions 与 encodingFormat
            List<String> inputs = request.resolveInputs();
            EmbeddingRequest embeddingRequest = buildRequest(
                inputs, request.getDimensions(), request.getEncodingFormat(), embeddingModel
            );

            // 3. 调用向量模型
            EmbeddingResponse response = embeddingModel.call(
                embeddingRequest
            );

            // 4. 落库用量
            Usage usage = response.getMetadata().getUsage();
            recordUsage(endpoint, usage, 0);

            // 5. 将每条向量结果转为 OpenAI embeddings.data 元素
            List<EmbeddingData> data = new ArrayList<>();
            int index = 0;
            for (Embedding embedding : response.getResults()) {
                EmbeddingData item = new EmbeddingData();
                // OpenAI 约定：单条对象类型固定为 "embedding"
                item.setObject("embedding");
                item.setIndex(index++);
                item.setEmbedding(embedding.getOutput());
                data.add(item);
            }

            // 6. 组装顶层响应：object=list + model + data + usage
            EmbeddingsResponse vo = new EmbeddingsResponse();
            vo.setObject("list");
            vo.setModel(request.getModel());
            vo.setData(data);
            EmbeddingUsage usageVo = new EmbeddingUsage();
            usageVo.setPromptTokens(usage.getPromptTokens());
            usageVo.setTotalTokens(usage.getTotalTokens());
            vo.setUsage(usageVo);
            return vo;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Embedding 调用失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 执行文档重排序。
     * <p>
     * 主流程：解析 ACTIVE 的 RERANK 明细 → 创建 RerankModel →
     * 同步 call → 尽力落库用量 → 返回兼容响应。
     * 不支持 Rerank 的协议会在创建阶段抛业务异常。
     * </p>
     *
     * @param request OpenAI 兼容风格 rerank 请求
     * @return OpenAI 兼容风格 rerank 响应
     */
    @Override
    public RerankResponse rerank(RerankRequest request) {
        // 1. 解析启用配置并创建 RerankModel（不支持 Rerank 的协议会在创建阶段抛错）
        ModelEndpoint endpoint = requireActiveEndpoint(
            ModelType.RERANK, request.getModel()
        );

        RerankModel rerankModel = modelClientRegistry.rerankModel(endpoint);

        try {
            // 2. 调用重排序模型（协议层只回 results + usage）
            RerankCallResult callResult = rerankModel.call(request);

            // 3. 落库用量（厂商未回 usage 时为 null，recordUsage 直接跳过）
            recordUsage(endpoint, callResult.usage(), 0);

            // 4. 组装对外 VO；model 回显请求侧标识（路由键），与 embeddings 一致
            return OpenAiRerankConverter.toResponse(callResult, request.getModel());
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Rerank 调用失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 执行图片生成。
     * <p>
     * 解析 ACTIVE 的 IMAGE 明细 → 按协议生成 → 记用量（{@code image_count} 为返回张数）。
     * </p>
     *
     * @param request OpenAI 风格 images/generations 请求
     * @return OpenAI 风格图片生成响应
     */
    @Override
    public ImageGenerationResponse generateImage(ImageGenerationRequest request) {
        ModelEndpoint endpoint = requireActiveEndpoint(ModelType.IMAGE, request.getModel());
        try {
            ImageGenerationResponse response = modelClientRegistry.generateImage(endpoint, request);
            int imageCount = Collections.isEmpty(response.getData()) ? 0 : response.getData().size();
            ImageGenerationResponse.Usage usage = response.getUsage();
            Integer promptTokens = null;
            Integer completionTokens = null;
            Integer totalTokens = null;
            if (usage != null) {
                promptTokens = usage.getPromptTokens();
                completionTokens = usage.getCompletionTokens();
                totalTokens = usage.getTotalTokens();
            }
            if (imageCount > 0 || totalTokens != null || completionTokens != null) {
                recordUsage(endpoint, new DefaultUsage(
                    Objects.requireNonNullElse(promptTokens, 0),
                    Objects.requireNonNullElse(completionTokens, 0),
                    Objects.requireNonNullElse(totalTokens, 0)
                ), imageCount);
            }
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("图片生成失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 提交视频生成任务并落库 {@code video_task}。
     *
     * @param request OpenAI 风格 videos 请求
     * @return 含厂商任务 ID 与状态的响应
     */
    @Override
    public VideoGenerationResponse submitVideo(VideoGenerationRequest request) {
        ModelEndpoint endpoint = requireActiveEndpoint(ModelType.VIDEO, request.getModel());
        try {
            VideoGenerationResponse response = modelClientRegistry.submitVideo(endpoint, request);
            VideoTaskAddDto addDto = new VideoTaskAddDto();
            addDto.setOrganId(PrincipalContextHolder.getOrganId());
            addDto.setProfileId(endpoint.profileId());
            addDto.setProviderTaskId(response.getId());
            addDto.setStatus(Objects.requireNonNullElse(response.getStatus(), SupportConstants.VIDEO_STATUS_QUEUED));
            videoTaskService.add(addDto);
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("视频生成提交失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 查询视频生成任务：本地任务 → 按 profile 取端点 → 查上游 → 完成时条件更新并记一次用量。
     *
     * @param taskId 厂商任务 ID
     * @return 最新状态响应
     */
    @Override
    public VideoGenerationResponse queryVideo(String taskId) {
        VideoTaskSelectDto selectDto = new VideoTaskSelectDto();
        selectDto.setProviderTaskId(taskId);
        List<VideoTaskVo> tasks = videoTaskService.selectList(selectDto);
        Asserts.notEmpty(tasks, SystemErrorCode.RESOURCE_NOT_FOUND, "video", taskId);
        VideoTaskVo task = tasks.getFirst();

        ModelEndpoint endpoint = requireEndpointByProfileId(task.getProfileId());
        try {
            VideoGenerationResponse response = modelClientRegistry.queryVideo(endpoint, taskId);
            syncVideoTask(task, endpoint, response);
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("视频生成查询失败, taskId={}", taskId, ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 执行语音识别：解析 ACTIVE 的 ASR 明细 → 按协议识别。
     * <p>
     * 识别按时长计费、厂商不返回 token，暂不写用量记录；录音与识别文本不落日志。
     * </p>
     *
     * @param file  音频文件
     * @param model 模型标识；为空时用默认配置
     * @return 识别响应
     */
    @Override
    public TranscriptionResponse transcribe(MultipartFile file, @Nullable String model) {
        Asserts.isTrue(Objects.nonNull(file) && !file.isEmpty(), NexusErrorCode.PARAM_INVALID, "file");
        ModelEndpoint endpoint = requireActiveEndpoint(ModelType.ASR, model);
        byte[] audio;
        try {
            audio = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException(NexusErrorCode.PARAM_INVALID, ex, "file");
        }
        try {
            return modelClientRegistry.transcribe(endpoint, audio);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("语音识别失败, model={}", endpoint.modelName(), ex);
            throw remoteFailure(endpoint, ex);
        }
    }

    /**
     * 按配置主键取接入端点（用于视频任务查询回填模型配置）。
     */
    private ModelEndpoint requireEndpointByProfileId(Long profileId) {
        ModelServiceProfileSelectDto selectDto = new ModelServiceProfileSelectDto();
        selectDto.setId(profileId);
        List<ModelEndpoint> endpoints = modelServiceProfileService.selectEndpoints(selectDto);
        Asserts.notEmpty(endpoints, SystemErrorCode.RESOURCE_NOT_FOUND, "model", profileId);
        return endpoints.getFirst();
    }

    /**
     * 同步本地视频任务状态；completed 用条件更新，仅影响 1 行时记用量。
     */
    private void syncVideoTask(VideoTaskVo task, ModelEndpoint endpoint, VideoGenerationResponse response) {
        String status = response.getStatus();
        if (SupportConstants.VIDEO_STATUS_COMPLETED.equals(status)) {
            VideoTaskPo entity = new VideoTaskPo();
            entity.setId(task.getId());
            entity.setUpdateTime(Moments.now());
            int rows = videoTaskDao.markCompleted(entity);
            if (rows == 1) {
                VideoGenerationResponse.Usage usage = response.getUsage();
                Integer completionTokens = null;
                Integer totalTokens = null;
                if (usage != null) {
                    completionTokens = usage.getCompletionTokens();
                    totalTokens = usage.getTotalTokens();
                }
                if (totalTokens != null || completionTokens != null) {
                    recordUsage(endpoint, new DefaultUsage(
                        0,
                        Objects.requireNonNullElse(completionTokens, 0),
                        Objects.requireNonNullElse(totalTokens, 0)
                    ), 0);
                }
            }
            return;
        }
        if (SupportConstants.VIDEO_STATUS_FAILED.equals(status)
            || SupportConstants.VIDEO_STATUS_QUEUED.equals(status)
            || SupportConstants.VIDEO_STATUS_IN_PROGRESS.equals(status)) {
            if (Strings.equals(status, task.getStatus())) {
                return;
            }
            VideoTaskPo entity = new VideoTaskPo();
            entity.setId(task.getId());
            entity.setStatus(status);
            entity.setUpdateTime(Moments.now());
            videoTaskDao.update(entity);
        }
    }

    /**
     * 厂商调用失败：能识别的归入上游错误，其余收敛为远程服务错误。
     *
     * @param endpoint 本次接入端点
     * @param ex       调用异常
     * @return 待抛出的异常
     */
    private static BusinessException remoteFailure(ModelEndpoint endpoint, Throwable ex) {
        UpstreamException upstream = UpstreamException.of(ex, endpoint.provider());
        if (Objects.nonNull(upstream)) {
            return upstream;
        }
        return new BusinessException(SystemErrorCode.REMOTE_SERVICE_ERROR, endpoint.provider(), ex.getMessage());
    }

    /**
     * 按模型类型、名称与能力请求头查询当前租户下启用中的接入端点。
     * <p>
     * 同时要求 profile 与 catalog 均为 {@link ModelStatus#ACTIVE}。
     * 带 {@link SupportConstants#HEADER_REQUIRE} 时：指定 model 且满足能力则用之，否则在 ACTIVE LLM 中选满足能力的
     * （优先默认），没有则 {@link NexusErrorCode#MODEL_CAPABILITY_MISSING}。
     * 未带能力头时：未指定模型名优先默认配置，否则取第一条。
     *
     * @param modelType 模型类型
     * @param modelName 请求中的 model 标识（对应目录 model_name），为空时不限定
     * @return 匹配的接入端点（含 apiKey）
     */
    private ModelEndpoint requireActiveEndpoint(ModelType modelType, @Nullable String modelName) {
        List<ModelCapability> required = modelType == ModelType.LLM
            ? ModelCapability.parseRequire(currentRequireHeader())
            : List.of();

        ModelServiceProfileSelectDto selectDto = new ModelServiceProfileSelectDto();
        // 有能力声明时查本机构全部 ACTIVE，再按能力筛选；否则可按 modelName 精确查
        if (required.isEmpty() && Strings.isNotBlank(modelName)) {
            selectDto.setModelName(modelName);
        }
        selectDto.setModelType(modelType.name());
        selectDto.setStatus(ModelStatus.ACTIVE.name());
        selectDto.setCatalogStatus(ModelStatus.ACTIVE.name());
        selectDto.setOrganId(PrincipalContextHolder.getOrganId());
        List<ModelEndpoint> endpoints = modelServiceProfileService.selectEndpoints(selectDto);

        if (!required.isEmpty()) {
            return selectByCapabilities(endpoints, modelName, required);
        }

        Asserts.notEmpty(endpoints, SystemErrorCode.RESOURCE_NOT_FOUND, "model", modelName);
        if (Strings.isNotBlank(modelName)) {
            return endpoints.getFirst();
        }
        return endpoints.stream()
            .filter(ModelEndpoint::defaultFlag)
            .findFirst()
            .orElse(endpoints.getFirst());
    }

    /**
     * 按能力声明选端点：指定 model 且满足则用；否则优先默认，再取第一个满足的。
     */
    private static ModelEndpoint selectByCapabilities(List<ModelEndpoint> endpoints, String modelName,
                                                      List<ModelCapability> required) {
        if (Strings.isNotBlank(modelName)) {
            for (ModelEndpoint endpoint : endpoints) {
                if (Strings.equals(modelName, endpoint.modelName()) && supportsAll(endpoint, required)) {
                    return endpoint;
                }
            }
        }
        List<ModelEndpoint> capable = new ArrayList<>();
        for (ModelEndpoint endpoint : endpoints) {
            if (supportsAll(endpoint, required)) {
                capable.add(endpoint);
            }
        }
        if (capable.isEmpty()) {
            String capability = required.stream().map(ModelCapability::code).collect(Collectors.joining(","));
            throw new BusinessException(NexusErrorCode.MODEL_CAPABILITY_MISSING, capability);
        }
        return capable.stream()
            .filter(ModelEndpoint::defaultFlag)
            .findFirst()
            .orElse(capable.getFirst());
    }

    /**
     * 端点是否同时满足全部能力声明。
     */
    private static boolean supportsAll(ModelEndpoint endpoint, List<ModelCapability> required) {
        for (ModelCapability capability : required) {
            if (capability == ModelCapability.VISION && !Boolean.TRUE.equals(endpoint.vision())) {
                return false;
            }
            if (capability == ModelCapability.VIDEO && !Boolean.TRUE.equals(endpoint.video())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 未声明能力时：请求含图片 / 视频而所选模型不支持则报错。
     */
    private static void validateInputSupport(ModelEndpoint endpoint, List<ChatMessage> messages) {
        if (!ModelCapability.parseRequire(currentRequireHeader()).isEmpty()) {
            return;
        }
        if (Collections.isEmpty(messages)) {
            return;
        }
        boolean hasImage = false;
        boolean hasVideo = false;
        for (ChatMessage message : messages) {
            List<ContentPart> parts = message.getParts();
            if (Collections.isEmpty(parts)) {
                continue;
            }
            for (ContentPart part : parts) {
                if (ContentPart.TYPE_IMAGE_URL.equals(part.type())) {
                    hasImage = true;
                } else if (ContentPart.TYPE_VIDEO_URL.equals(part.type())) {
                    hasVideo = true;
                }
            }
        }
        if (hasImage && !Boolean.TRUE.equals(endpoint.vision())) {
            throw new BusinessException(NexusErrorCode.MODEL_INPUT_UNSUPPORTED, ContentPart.TYPE_IMAGE_URL);
        }
        if (hasVideo && !Boolean.TRUE.equals(endpoint.video())) {
            throw new BusinessException(NexusErrorCode.MODEL_INPUT_UNSUPPORTED, ContentPart.TYPE_VIDEO_URL);
        }
    }

    /**
     * 将所选模型的合并能力写入当前响应头；值为空不写。无 HTTP 响应时忽略。
     */
    private void writeModelCapabilityHeaders(ModelEndpoint endpoint) {
        HttpServletResponse response = currentResponse();
        if (Objects.isNull(response)) {
            return;
        }
        response.setHeader(SupportConstants.HEADER_MODEL, endpoint.modelName());
        if (Objects.nonNull(endpoint.contextWindow())) {
            response.setHeader(SupportConstants.HEADER_CONTEXT_WINDOW, String.valueOf(endpoint.contextWindow()));
        }
        if (Objects.nonNull(endpoint.maxTokens())) {
            response.setHeader(SupportConstants.HEADER_MAX_TOKENS, String.valueOf(endpoint.maxTokens()));
        }
        if (Objects.nonNull(endpoint.vision())) {
            response.setHeader(SupportConstants.HEADER_VISION, String.valueOf(endpoint.vision()));
        }
        if (Objects.nonNull(endpoint.video())) {
            response.setHeader(SupportConstants.HEADER_VIDEO, String.valueOf(endpoint.video()));
        }
    }

    /**
     * @return 当前 {@link SupportConstants#HEADER_REQUIRE}；无请求上下文时为 null
     */
    private static @Nullable String currentRequireHeader() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return null;
        }
        return servletAttrs.getRequest().getHeader(SupportConstants.HEADER_REQUIRE);
    }

    /**
     * @return 当前响应；无请求上下文时为 null
     */
    private static @Nullable HttpServletResponse currentResponse() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return null;
        }
        return servletAttrs.getResponse();
    }

    /**
     * 组装 Spring AI {@link EmbeddingRequest}。
     * <p>
     * 仅 {@link OpenAiEmbeddingModel} 会附加自定义 options：正数 dimensions 时覆盖维度，
     * 并写入编码格式。编码格式缺省为 {@code base64}。其它实现不附加自定义 options。
     *
     * @param inputs         已归一的文本列表
     * @param dimensions     可选维度覆盖
     * @param encodingFormat 可选编码格式，{@code float} 或 {@code base64}
     * @param embeddingModel 当前 Embedding 客户端
     * @return EmbeddingRequest
     */
    private static EmbeddingRequest buildRequest(List<String> inputs, Integer dimensions, String encodingFormat, EmbeddingModel embeddingModel) {
        if (!(embeddingModel instanceof OpenAiEmbeddingModel openAi)) {
            return new EmbeddingRequest(inputs, null);
        }

        OpenAiEmbeddingOptions.Builder builder = OpenAiEmbeddingOptions.builder();
        builder.from(openAi.getOptions());
        if (Objects.nonNull(dimensions) && dimensions > 0) {
            builder.dimensions(dimensions);
        }
        builder.encodingFormat(resolveEncodingFormat(encodingFormat));
        return new EmbeddingRequest(inputs, builder.build());
    }

    /**
     * 将请求中的编码格式解析为 Spring AI 枚举。空白视为缺省 {@code base64}。
     *
     * @param encodingFormat 请求字段，可为 null
     * @return float 或 base64
     */
    static OpenAiEmbeddingOptions.EncodingFormat resolveEncodingFormat(String encodingFormat) {
        if (Strings.isBlank(encodingFormat)) {
            return OpenAiEmbeddingOptions.EncodingFormat.BASE64;
        }
        if ("float".equalsIgnoreCase(encodingFormat.trim())) {
            return OpenAiEmbeddingOptions.EncodingFormat.FLOAT;
        }
        if ("base64".equalsIgnoreCase(encodingFormat.trim())) {
            return OpenAiEmbeddingOptions.EncodingFormat.BASE64;
        }
        throw new BusinessException(SystemErrorCode.PARAM_VAL_INVALID, "encodingFormat");
    }

    /**
     * 将本次调用的 token 用量写入用量表。
     * <p>
     * {@code usage} 为空时直接返回；落库异常只打 warn，不抛出，避免影响主调用结果。
     *
     * @param endpoint   本次使用的接入端点
     * @param usage      Spring AI 用量元数据，可为 null
     * @param imageCount 生成图片张数（非图片调用传 0）
     */
    private void recordUsage(ModelEndpoint endpoint, Usage usage, int imageCount) {
        if (Objects.isNull(usage)) {
            // 部分厂商/兼容网关可能不回 usage
            return;
        }

        try {
            // 配置字段 + usage token -> 用量 DTO，再补 imageCount 与当前租户 organId
            ModelUsageRecordConverter instance = ModelUsageRecordConverter.INSTANCE;
            ModelUsageRecordDto usageRecord = instance.fromProfileAndUsage(
                endpoint, usage
            );
            usageRecord.setImageCount(imageCount);
            usageRecord.setOrganId(PrincipalContextHolder.getOrganId());
            modelUsageRecordService.save(usageRecord);
        } catch (Exception ex) {
            // 用量落库失败只告警，避免拖垮主调用
            log.warn("模型用量记录落库失败, model={}", endpoint.modelName(), ex);
        }
    }
}
