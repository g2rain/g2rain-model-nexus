package com.g2rain.model.nexus.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 当前机构可用 LLM 的能力与合并后的可调默认。
 *
 * @author alpha
 * @since 2026/12/15
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "模型能力 VO")
public class ModelCapabilityVo {

    /**
     * 模型调用标识
     */
    @Schema(description = "模型调用标识")
    private String modelName;

    /**
     * 是否默认
     */
    @Schema(description = "是否默认")
    private Boolean defaultFlag;

    /**
     * 支持图片输入
     */
    @Schema(description = "支持图片输入[0:否,1:是]")
    private Boolean vision;

    /**
     * 支持视频输入
     */
    @Schema(description = "支持视频输入[0:否,1:是]")
    private Boolean video;

    /**
     * 支持函数调用
     */
    @Schema(description = "支持函数调用[0:否,1:是]")
    private Boolean toolCalling;

    /**
     * 推理模型
     */
    @Schema(description = "推理模型[0:否,1:是]")
    private Boolean reasoning;

    /**
     * 上下文窗口（配置优先，其次目录）
     */
    @Schema(description = "上下文窗口 token 数（合并结果）")
    private Integer contextWindow;

    /**
     * 最大输出 token（配置优先，其次目录）
     */
    @Schema(description = "最大输出 token 数（合并结果）")
    private Integer maxTokens;
}
