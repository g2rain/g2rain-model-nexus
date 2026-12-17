package com.g2rain.model.nexus.service.impl;

import com.g2rain.common.exception.SystemErrorCode;
import com.g2rain.common.id.IdGenerator;
import com.g2rain.common.model.PageData;
import com.g2rain.common.model.PageSelectListDto;
import com.g2rain.common.utils.Asserts;
import com.g2rain.common.utils.Moments;
import com.g2rain.common.validation.Validations;
import com.g2rain.model.nexus.converter.VideoTaskConverter;
import com.g2rain.model.nexus.dao.VideoTaskDao;
import com.g2rain.model.nexus.dao.po.VideoTaskPo;
import com.g2rain.model.nexus.dto.VideoTaskAddDto;
import com.g2rain.model.nexus.dto.VideoTaskDto;
import com.g2rain.model.nexus.dto.VideoTaskEditDto;
import com.g2rain.model.nexus.dto.VideoTaskSelectDto;
import com.g2rain.model.nexus.service.VideoTaskService;
import com.g2rain.model.nexus.vo.VideoTaskVo;
import com.g2rain.mybatis.pagination.PageContext;
import com.g2rain.mybatis.pagination.model.Page;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 视频生成任务服务实现类
 * 表名: video_task
 *
 * @author G2rain Generator
 */
@Service(value = "videoTaskServiceImpl")
public class VideoTaskServiceImpl implements VideoTaskService {

    @Resource(name = "videoTaskDao")
    private VideoTaskDao videoTaskDao;

    private IdGenerator idGenerator;

    @Qualifier("idGenerator")
    @Autowired(required = false)
    public void setIdGenerator(IdGenerator idGenerator) {
        this.idGenerator = idGenerator;
    }

    @Override
    public List<VideoTaskVo> selectList(VideoTaskSelectDto selectDto) {
        return videoTaskDao.selectList(selectDto)
            .stream()
            .map(VideoTaskConverter.INSTANCE::po2vo)
            .toList();
    }

    @Override
    public PageData<VideoTaskVo> selectPage(PageSelectListDto<VideoTaskSelectDto> selectDto) {
        Page<VideoTaskPo> page = PageContext.of(selectDto.getPageNum(), selectDto.getPageSize(), () ->
            videoTaskDao.selectList(selectDto.getQuery())
        );
        List<VideoTaskVo> result = page.getResult()
            .stream()
            .map(VideoTaskConverter.INSTANCE::po2vo)
            .toList();
        return PageData.of(page.getPageNum(), page.getPageSize(), page.getTotal(), result);
    }

    /**
     * 新增数据。
     *
     * @param addDto 新增入参
     * @return 新增记录的主键
     */
    @Override
    public Long add(VideoTaskAddDto addDto) {
        return save(VideoTaskConverter.INSTANCE.add2dto(addDto));
    }

    /**
     * 修改数据；只传要修改的字段，未传的字段不修改。
     *
     * @param editDto 修改入参
     * @return 修改记录的主键
     */
    @Override
    public Long edit(VideoTaskEditDto editDto) {
        return save(VideoTaskConverter.INSTANCE.edit2dto(editDto));
    }

    @Override
    public Long save(VideoTaskDto dto) {
        Validations.validateSave(dto);

        // 转换 DTO 为 PO
        VideoTaskPo entity = VideoTaskConverter.INSTANCE.dto2po(dto);

        // 判断是新增还是更新
        Long id = entity.getId();
        if (Objects.isNull(id) || id == 0) {
            // 新增：使用IdGenerator生成主键
            entity.setId(idGenerator.generateId());
            LocalDateTime now = Moments.now();
            entity.setUpdateTime(now);
            entity.setCreateTime(now);
            int success = videoTaskDao.insert(entity);
            Asserts.greaterThan(success, 0, SystemErrorCode.CREATE_DATA_ERROR);
        } else {
            VideoTaskPo existing = videoTaskDao.selectById(id);
            Asserts.isTrue(Objects.nonNull(existing), SystemErrorCode.DATA_NOT_EXISTS, id);
            // 更新：直接更新
            entity.setUpdateTime(Moments.now());
            int success = videoTaskDao.update(entity);
            Asserts.greaterThan(success, 0, SystemErrorCode.UPDATE_DATA_ERROR, id);
        }

        return entity.getId();
    }

    @Override
    public int delete(Long id) {
        VideoTaskPo existing = videoTaskDao.selectById(id);
        Asserts.isTrue(Objects.nonNull(existing), SystemErrorCode.DATA_NOT_EXISTS, id);
        return videoTaskDao.delete(id);
    }
}