package com.g2rain.model.nexus.controller;

import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.model.Result;
import com.g2rain.model.nexus.api.VideoTaskApi;
import com.g2rain.model.nexus.dto.VideoTaskAddDto;
import com.g2rain.model.nexus.dto.VideoTaskDto;
import com.g2rain.model.nexus.dto.VideoTaskEditDto;
import com.g2rain.model.nexus.dto.VideoTaskSelectDto;
import com.g2rain.model.nexus.service.VideoTaskService;
import com.g2rain.model.nexus.vo.VideoTaskVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 视频生成任务控制器
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@RestController
@RequestMapping("/video_task")
public class VideoTaskController implements VideoTaskApi {

    @Resource(name = "videoTaskServiceImpl")
    private VideoTaskService videoTaskService;

    @Override
    public Result<List<VideoTaskVo>> selectList(VideoTaskSelectDto selectDto) {
        return Result.success(videoTaskService.selectList(selectDto));
    }

    @Override
    public Result<PageData<VideoTaskVo>> selectPage(PageSelectListDto<VideoTaskSelectDto> selectDto) {
        return Result.successPage(videoTaskService.selectPage(selectDto));
    }

    @PostMapping("/save")
    @Operation(summary = "新增或更新视频生成任务信息", description = "新增或更新视频生成任务基础信息")
    public Result<Long> save(@RequestBody VideoTaskDto dto) {
        return Result.success(videoTaskService.save(dto));
    }

    /**
     * 新增数据。
     *
     * @param dto 新增入参
     * @return 新增记录的主键
     */
    @PostMapping("/add")
    @Operation(summary = "新增视频生成任务", description = "新增视频生成任务，必填字段在请求参数中单独标记")
    public Result<Long> add(@RequestBody @Validated VideoTaskAddDto dto) {
        return Result.success(videoTaskService.add(dto));
    }

    /**
     * 修改数据；只传要修改的字段，未传的字段不修改。
     *
     * @param dto 修改入参
     * @return 修改记录的主键
     */
    @PostMapping("/edit")
    @Operation(summary = "修改视频生成任务", description = "修改视频生成任务：只传要修改的字段，未传的字段不修改")
    public Result<Long> edit(@RequestBody @Validated VideoTaskEditDto dto) {
        return Result.success(videoTaskService.edit(dto));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除视频生成任务记录", description = "根据主键删除视频生成任务记录")
    public Result<Integer> delete(@Parameter(description = "视频生成任务标识") @PathVariable Long id) {
        return Result.success(videoTaskService.delete(id));
    }
}