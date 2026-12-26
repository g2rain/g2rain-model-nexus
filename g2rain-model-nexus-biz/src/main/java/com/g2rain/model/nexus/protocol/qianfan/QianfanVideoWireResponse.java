package com.g2rain.model.nexus.protocol.qianfan;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * 千帆视频接口响应报文，兼容两种形态：
 * <ul>
 *     <li>蒸汽机、ERNIE-Wizshot：任务 ID、状态、结果都在顶层；</li>
 *     <li>Qianfan-Video-V4：提交结果在 {@code data}，查询结果在 {@code task}（此时顶层 {@code status} 只表示查询本身是否成功）。</li>
 * </ul>
 *
 * @author alpha
 * @since 2026/12/26
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record QianfanVideoWireResponse(@Nullable String code, @Nullable String message,
                                @JsonProperty("task_id") @Nullable String taskId,
                                @Nullable String status, @Nullable Content content,
                                @Nullable JsonNode error, @Nullable Data data, @Nullable Task task) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(@JsonProperty("task_id") @Nullable String taskId) {

    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Task(@Nullable String id, @Nullable String status, @Nullable Content content, @Nullable Error error) {

    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Content(@JsonProperty("video_url") @Nullable String videoUrl, @Nullable String url) {

    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Error(@Nullable String code, @Nullable String message) {

    }
}
