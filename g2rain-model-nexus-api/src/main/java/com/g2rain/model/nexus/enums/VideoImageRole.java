package com.g2rain.model.nexus.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 视频参考图用法：首帧或参考图。
 *
 * @author alpha
 * @since 2026/12/21
 */
@Schema(description = "视频参考图用法")
public enum VideoImageRole {

    /**
     * 首帧。
     */
    @Schema(description = "首帧")
    FIRST_FRAME,

    /**
     * 参考图。
     */
    @Schema(description = "参考图")
    REFERENCE
}
