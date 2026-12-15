package com.g2rain.model.nexus.dto;


import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.g2rain.model.nexus.schema.ChatMessage;
import com.g2rain.model.nexus.schema.ChatTool;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * OpenAI 风格 Chat Completions 请求体。
 * <p>
 * 对应 {@code POST /v1/chat/completions}：按 {@code model} 路由接入配置，
 * {@code messages} 为多轮对话上下文，可选 {@code tools} 供模型发起工具调用。
 * 未声明字段由 {@link #putExtension} 收入 {@code extensions}，序列化时平铺。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "Chat Completions 请求")
public class ChatCompletionRequest {

    /**
     * 模型标识（对应目录 model_name）。
     */
    @Schema(description = "模型标识")
    private String model;

    /**
     * 对话消息列表；至少一条。
     */
    @NotEmpty
    @Schema(description = "对话消息列表")
    private List<@Valid ChatMessage> messages;

    /**
     * 可供模型选择的 tools；为空则纯文本对话。
     */
    @Schema(description = "可供模型选择的 tools；为空则纯文本对话")
    private List<@Valid ChatTool> tools;

    /**
     * 采样温度。
     */
    @Schema(description = "采样温度")
    private Double temperature;

    /**
     * nucleus 采样阈值上限。
     */
    @JsonProperty("top_p")
    @Schema(description = "nucleus 采样概率上限")
    private Double topP;

    /**
     * 最大输出 token。
     */
    @JsonProperty("max_tokens")
    @Schema(description = "最大输出 token")
    private Integer maxTokens;

    /**
     * 最大补全 token（与 max_tokens 二选一语义，取值时 max_tokens 优先）。
     */
    @JsonProperty("max_completion_tokens")
    @Schema(description = "最大补全 token")
    private Integer maxCompletionTokens;

    /**
     * 停止序列；兼容单个字符串。
     */
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    @Schema(description = "停止序列")
    private List<String> stop;

    /**
     * 是否流式；为 true 时返回 SSE。
     */
    @Schema(description = "是否流式")
    private Boolean stream;

    /**
     * 流式选项；{@code include_usage} 控制是否把 usage 块发给客户端。
     */
    @JsonProperty("stream_options")
    @Schema(description = "流式选项")
    private Map<String, Object> streamOptions;

    /**
     * 其余未声明字段；反序列化收入，序列化平铺到顶层。
     */
    @Schema(hidden = true)
    private Map<String, Object> extensions;

    /**
     * 收入未知 JSON 字段到 {@link #extensions}。
     *
     * @param key   字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void putExtension(String key, Object value) {
        if (Objects.isNull(extensions)) {
            extensions = new LinkedHashMap<>();
        }

        extensions.put(key, value);
    }

    /**
     * 序列化时将 {@link #extensions} 平铺到 JSON 顶层。
     *
     * @return 扩展字段；可能为 null
     */
    @JsonAnyGetter
    public Map<String, Object> getExtensions() {
        return extensions;
    }
}
