package com.g2rain.model.nexus.dto;

import com.g2rain.common.model.BaseDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import com.g2rain.common.validation.CreateGroup;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 视频生成任务查询DTO
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "视频生成任务 DTO")
public class VideoTaskDto extends BaseDto {

    /**
     * 机构标识
     */
    @NotNull(groups = CreateGroup.class)
    @Schema(description = "机构标识（新增必填）")
    private Long organId;

    /**
     * 模型服务配置标识
     */
    @NotNull(groups = CreateGroup.class)
    @Schema(description = "模型服务配置标识（新增必填）")
    private Long profileId;

    /**
     * 厂商任务标识
     */
    @NotBlank(groups = CreateGroup.class)
    @Size(max = 128)
    @Schema(description = "厂商任务标识（新增必填）", maxLength = 128)
    private String providerTaskId;

    /**
     * 状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]
     */
    @NotBlank(groups = CreateGroup.class)
    @Size(max = 32)
    @Schema(description = "状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]（新增必填）", maxLength = 32)
    private String status;
}
