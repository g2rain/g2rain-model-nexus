package com.g2rain.model.nexus.schema;


import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.g2rain.common.utils.Collections;
import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.enums.MessageRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * OpenAI Chat Completions 单条消息（messages[] 元素）。
 * <p>
 * 按 {@link MessageRole} 承载 system / user / assistant / tool 语义；
 * assistant 可带 {@code tool_calls}，tool 回执通过 {@code tool_call_id} 关联。
 * {@code content} 可为纯文本字符串或内容块数组；媒体块落在 {@link #parts}。
 *
 * @author alpha
 * @since 2026/8/1
 */
@Setter
@Getter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Chat message")
@JsonIgnoreProperties(ignoreUnknown = true)
public class ChatMessage {
    @NotNull
    @Schema(description = "角色：system / user / assistant / tool")
    private MessageRole role;

    /**
     * 纯文本内容（内容块数组时为文本块按序拼接结果）
     */
    @Getter
    @Setter
    @Schema(description = "文本内容；assistant 仅 tool_calls 时可为空")
    private String content;

    /**
     * 媒体等内容块（不含 text）；由 {@code content} 数组反序列化拆出。
     */
    @JsonIgnore
    private List<ContentPart> parts;

    @JsonProperty("tool_calls")
    @Schema(description = "assistant 发起的 tool_calls")
    private List<ChatToolCall> toolCalls;

    @JsonProperty("tool_call_id")
    @Schema(description = "tool 消息对应的 tool_call_id")
    private String toolCallId;

    @Schema(description = "tool 名称（可选）")
    private String name;

    /**
     * 接收 OpenAI {@code content}：字符串或内容块数组。
     *
     * @param node JSON 节点
     */
    @JsonSetter("content")
    public void setContentNode(JsonNode node) {
        if (Objects.isNull(node) || node.isNull()) {
            this.content = null;
            this.parts = null;
            return;
        }
        if (node.isString()) {
            this.content = node.asString();
            this.parts = null;
            return;
        }
        if (!node.isArray()) {
            this.content = null;
            this.parts = null;
            return;
        }
        StringBuilder text = new StringBuilder();
        List<ContentPart> media = new ArrayList<>();
        for (JsonNode item : node) {
            ContentPart part = ContentPart.fromJson(item);
            if (Objects.isNull(part)) {
                continue;
            }
            if (ContentPart.TYPE_TEXT.equals(part.type())) {
                if (Strings.isNotBlank(part.text())) {
                    text.append(part.text());
                }
            } else {
                media.add(part);
            }
        }
        this.content = text.isEmpty() ? null : text.toString();
        this.parts = media.isEmpty() ? null : List.copyOf(media);
    }

    /**
     * 写出 OpenAI {@code content}：无媒体时为字符串，否则为内容块数组（文本在前）。
     *
     * @return 字符串或内容块列表
     */
    @JsonGetter("content")
    public Object getContentNode() {
        if (Collections.isEmpty(parts)) {
            return content;
        }
        List<ContentPart> out = new ArrayList<>(parts.size() + 1);
        if (Strings.isNotBlank(content)) {
            out.add(ContentPart.text(content));
        }
        out.addAll(parts);
        return out;
    }
}
