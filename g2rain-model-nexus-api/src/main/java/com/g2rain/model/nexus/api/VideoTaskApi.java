package com.g2rain.model.nexus.api;

import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.model.Result;
import com.g2rain.model.nexus.dto.VideoTaskSelectDto;
import com.g2rain.model.nexus.vo.VideoTaskVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;


/**
 * 视频生成任务API接口
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@Tag(name = "视频生成任务", description = "视频生成任务相关接口")
public interface VideoTaskApi {

    /**
     * 根据条件查询列表
     *
     * @param selectDto 查询条件 DTO
     * @return 数据列表
     */
    @GetMapping("/list")
    @Operation(summary = "查询视频生成任务列表", description = "根据查询条件返回视频生成任务列表")
    Result<List<VideoTaskVo>> selectList(VideoTaskSelectDto selectDto);

    /**
     * 根据条件分页查询
     *
     * @param selectDto 查询条件DTO（包含分页参数）
     * @return 分页数据
     */
    @GetMapping("/page")
    @Operation(summary = "分页查询视频生成任务列表", description = "分页查询视频生成任务列表")
    Result<PageData<VideoTaskVo>> selectPage(PageSelectListDto<VideoTaskSelectDto> selectDto);
}