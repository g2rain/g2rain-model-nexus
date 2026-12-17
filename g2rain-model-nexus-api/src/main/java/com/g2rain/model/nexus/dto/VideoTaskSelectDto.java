package com.g2rain.model.nexus.dto;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import com.g2rain.common.model.BaseSelectListDto;
import io.swagger.v3.oas.annotations.media.Schema;


/**
 * 视频生成任务查询入参DTO
 * 用于VideoTaskDao.selectList方法的条件筛选
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "视频生成任务查询入参 DTO")
public class VideoTaskSelectDto extends BaseSelectListDto {

    /**
     * 机构标识
     */
    @Schema(description = "机构标识")
    private Long organId;

    /**
     * 模型服务配置标识
     */
    @Schema(description = "模型服务配置标识")
    private Long profileId;

    /**
     * 厂商任务标识
     */
    @Schema(description = "厂商任务标识")
    private String providerTaskId;

    /**
     * 状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]
     */
    @Schema(description = "状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]")
    private String status;
}