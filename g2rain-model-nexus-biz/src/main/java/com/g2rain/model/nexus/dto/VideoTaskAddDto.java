package com.g2rain.model.nexus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 视频生成任务新增入参
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@Setter
@Getter
@NoArgsConstructor
@Schema(description = "视频生成任务新增入参")
public class VideoTaskAddDto {

    /**
     * 机构标识
     */
    @NotNull
    @Schema(description = "机构标识")
    private Long organId;

    /**
     * 模型服务配置标识
     */
    @NotNull
    @Schema(description = "模型服务配置标识")
    private Long profileId;

    /**
     * 厂商任务标识
     */
    @NotBlank
    @Size(max = 128)
    @Schema(description = "厂商任务标识", maxLength = 128)
    private String providerTaskId;

    /**
     * 状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]
     */
    @NotBlank
    @Size(max = 32)
    @Schema(description = "状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]", maxLength = 32)
    private String status;
}
