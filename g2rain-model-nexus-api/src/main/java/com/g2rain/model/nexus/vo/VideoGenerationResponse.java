package com.g2rain.model.nexus.vo;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

/**
 * OpenAI 风格视频生成响应。
 * <p>
 * 提交返回 {@code id} + {@code status}；查询完成时带 {@code url}，失败时带 {@code error}。
 * {@code usage} 供内部落库。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "视频生成响应")
@JsonIgnoreProperties(ignoreUnknown = true)
public class VideoGenerationResponse {

    /**
     * 厂商任务 ID（亦作为 {@code /v1/videos/{id}} 路径参数）。
     */
    @Schema(description = "任务 ID")
    private String id;

    /**
     * 状态：{@code queued} / {@code in_progress} / {@code completed} / {@code failed}。
     */
    @Schema(description = "任务状态")
    private String status;

    /**
     * 完成后的视频下载地址。
     */
    @Nullable
    @Schema(description = "视频 URL")
    private String url;

    /**
     * 失败时的错误信息。
     */
    @Nullable
    @Schema(description = "错误信息")
    private String error;

    /**
     * 用量（完成时厂商可能返回）。
     */
    @Nullable
    @Schema(description = "用量")
    private Usage usage;

    /**
     * 视频生成用量。
     */
    @Setter
    @Getter
    @NoArgsConstructor
    @Schema(description = "视频生成用量")
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        @JsonProperty("completion_tokens")
        @Schema(description = "输出 token 数")
        private Integer completionTokens;

        @JsonProperty("total_tokens")
        @Schema(description = "总 token 数")
        private Integer totalTokens;
    }
}
