package com.g2rain.model.nexus.vo;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * OpenAI 风格图片生成响应。
 * <p>
 * {@code data[]} 元素含 {@code url} 或 {@code b64_json}；
 * {@code usage} 供内部落库，原样反映厂商返回的 token。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "图片生成响应")
@JsonIgnoreProperties(ignoreUnknown = true)
public class ImageGenerationResponse {

    /**
     * 生成结果列表。
     */
    @Schema(description = "生成结果列表")
    private List<ImageData> data;

    /**
     * 用量（厂商未回时为空）。
     */
    @Nullable
    @Schema(description = "用量")
    private Usage usage;

    /**
     * 单张生成结果。
     */
    @Setter
    @Getter
    @NoArgsConstructor
    @Schema(description = "单张图片结果")
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ImageData {

        /**
         * 图片下载地址。
         */
        @Nullable
        @Schema(description = "图片 URL")
        private String url;

        /**
         * 图片 base64 内容。
         */
        @Nullable
        @JsonProperty("b64_json")
        @Schema(description = "图片 base64")
        private String b64Json;
    }

    /**
     * 图片生成用量。
     */
    @Setter
    @Getter
    @NoArgsConstructor
    @Schema(description = "图片生成用量")
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Usage {

        @JsonProperty("prompt_tokens")
        @Schema(description = "输入 token 数")
        private Integer promptTokens;

        @JsonProperty("completion_tokens")
        @Schema(description = "输出 token 数")
        private Integer completionTokens;

        @JsonProperty("total_tokens")
        @Schema(description = "总 token 数")
        private Integer totalTokens;
    }
}
