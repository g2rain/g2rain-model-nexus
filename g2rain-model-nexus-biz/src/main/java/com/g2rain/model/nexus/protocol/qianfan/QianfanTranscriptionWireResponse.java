package com.g2rain.model.nexus.protocol.qianfan;


import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 千帆音频文件转写极速版响应。
 *
 * @param errorCode     错误码；0 或缺失表示成功
 * @param errorMessage  错误信息；百度网关层的报错字段名为 {@code error_msg}
 * @param audioDuration 音频时长（毫秒）
 * @param result        完整转写结果
 * @author alpha
 * @since 2027/1/1
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record QianfanTranscriptionWireResponse(@Nullable @JsonProperty("error_code") Integer errorCode,
                                        @Nullable @JsonProperty("error_message") @JsonAlias("error_msg") String errorMessage,
                                        @Nullable @JsonProperty("audio_duration") Long audioDuration,
                                        @Nullable @JsonProperty("result") List<String> result) {
}
