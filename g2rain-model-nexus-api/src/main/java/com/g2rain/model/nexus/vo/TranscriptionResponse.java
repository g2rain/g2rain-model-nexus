package com.g2rain.model.nexus.vo;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

/**
 * OpenAI 风格语音识别响应。
 *
 * @author alpha
 * @since 2027/1/1
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "语音识别响应")
@JsonIgnoreProperties(ignoreUnknown = true)
public class TranscriptionResponse {

    /**
     * 识别文本；录音里没有人声时为空串。
     */
    @Schema(description = "识别文本；没有人声时为空串")
    private String text;

    /**
     * 音频时长（秒）；厂商未返回时为空。
     */
    @Nullable
    @Schema(description = "音频时长（秒）")
    private Double duration;
}
