package com.g2rain.model.nexus.dto;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.g2rain.model.nexus.enums.VideoImageRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * OpenAI 风格视频生成提交请求体。
 * <p>
 * 对应 {@code POST /v1/videos}：{@code model}、{@code prompt}，
 * 可选 {@code seconds}、{@code size}。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "视频生成请求")
@JsonIgnoreProperties(ignoreUnknown = true)
public class VideoGenerationRequest {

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
     * 时长（秒），字符串形式（与 OpenAI Videos 一致）。
     */
    @Schema(description = "时长（秒）")
    private String seconds;

    /**
     * 输出尺寸或比例，如 {@code 1280x720} / {@code 16:9}。
     */
    @Schema(description = "输出尺寸或比例")
    private String size;

    /**
     * 参考图：URL 或 data URL。
     */
    @Schema(description = "参考图：URL 或 data URL")
    private List<String> images;

    /**
     * 参考图用法：首帧或参考图。
     */
    @Schema(description = "参考图用法：首帧或参考图")
    private VideoImageRole imageRole;
}
