package com.g2rain.model.nexus.dao.po;

import com.g2rain.common.model.BasePo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


/**
 * 视频生成任务返回Po
 * 关联表名: video_task
 * 功能：封装实体数据，继承BasePo复用基础字段逻辑
 *
 * @author G2rain Generator
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class VideoTaskPo extends BasePo {

    /**
     * 机构标识
     */
    private Long organId;

    /**
     * 模型服务配置标识
     */
    private Long profileId;

    /**
     * 厂商任务标识
     */
    private String providerTaskId;

    /**
     * 状态[queued:排队中, in_progress:生成中, completed:已完成, failed:失败]
     */
    private String status;

    /**
     * 删除标识[0:未删除, 1:已删除]
     */
    private Boolean deleteFlag;
}