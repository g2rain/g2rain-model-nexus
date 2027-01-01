package com.g2rain.model.nexus.service;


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
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

/**
 * OpenAI 兼容模型调用服务。
 * <p>
 * 负责按 {@code model} 解析启用中的接入明细、按协议创建客户端、
 * 执行 Chat / Embedding / Rerank / 图片生成 / 视频生成 / 语音识别，并转换为 OpenAI 风格响应。
 *
 * @author alpha
 * @see com.g2rain.model.nexus.service.impl.OpenAiCompatibleServiceImpl
 * @since 2026/8/1
 */
public interface OpenAiCompatibleService {

    /**
     * 执行对话补全。
     *
     * @param request OpenAI 风格 chat.completions 请求
     * @return OpenAI 风格 chat.completion 响应
     */
    ChatCompletionResponse chat(ChatCompletionRequest request);

    /**
     * 执行流式对话补全。
     * <p>
     * 端点解析、取流式模型、组装 options 在开流前同步完成；失败直接抛出。
     * 完成时记用量；取消或出错不记。
     *
     * @param request OpenAI 风格 chat.completions 请求
     * @return Spring AI 流式块
     */
    Flux<ChatResponse> stream(ChatCompletionRequest request);

    /**
     * 执行文本向量化。
     *
     * @param request OpenAI 风格 embeddings 请求
     * @return OpenAI 风格 embeddings 响应
     */
    EmbeddingsResponse embed(EmbeddingsRequest request);

    /**
     * 执行文档重排序。
     *
     * @param request OpenAI 兼容风格 rerank 请求
     * @return OpenAI 兼容风格 rerank 响应
     */
    RerankResponse rerank(RerankRequest request);

    /**
     * 执行图片生成。
     *
     * @param request OpenAI 风格 images/generations 请求
     * @return OpenAI 风格图片生成响应
     */
    ImageGenerationResponse generateImage(ImageGenerationRequest request);

    /**
     * 提交视频生成任务。
     *
     * @param request OpenAI 风格 videos 请求
     * @return 含厂商任务 ID 与状态的响应
     */
    VideoGenerationResponse submitVideo(VideoGenerationRequest request);

    /**
     * 查询视频生成任务。
     *
     * @param taskId 厂商任务 ID
     * @return 最新状态响应
     */
    VideoGenerationResponse queryVideo(String taskId);

    /**
     * 执行语音识别。
     *
     * @param file  音频文件
     * @param model 模型标识；为空时用默认配置
     * @return 识别响应
     */
    TranscriptionResponse transcribe(MultipartFile file, @Nullable String model);
}
