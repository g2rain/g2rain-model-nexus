package com.g2rain.model.nexus.dto;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * OpenAI 风格图片生成请求体。
 * <p>
 * 对应 {@code POST /v1/images/generations}：{@code model}、{@code prompt}，
 * 可选 {@code n}、{@code size}、{@code response_format}（缺省 {@code url}）。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "图片生成请求")
@JsonIgnoreProperties(ignoreUnknown = true)
public class ImageGenerationRequest {

    /**
     * 模型标识（对应目录 model_name）。
     */
    @Schema(description = "模型标识")
    private String model;

    /**
     * 画面描述提示词。
     */
    @NotBlank
    @Schema(description = "画面描述提示词")
    private String prompt;

    /**
     * 生成张数；未指定由厂商默认（通常为 1）。
     */
    @Schema(description = "生成张数")
    private Integer n;

    /**
     * 输出尺寸，如 {@code 1024x1024} 或厂商支持的档位。
     */
    @Schema(description = "输出尺寸")
    private String size;

    /**
     * 响应格式：{@code url} 或 {@code b64_json}；缺省 {@code url}。
     */
    @JsonProperty("response_format")
    @Schema(description = "响应格式：url 或 b64_json，缺省 url")
    private String responseFormat;

    /**
     * 参考图：URL 或 data URL。
     */
    @Schema(description = "参考图：URL 或 data URL")
    private List<String> images;
}
