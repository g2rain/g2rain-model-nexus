package com.g2rain.model.nexus.converter;

import com.g2rain.common.converter.CommonConverter;
import com.g2rain.model.nexus.dao.po.ModelServiceDetailPo;
import com.g2rain.model.nexus.dao.po.ModelServiceProfilePo;
import com.g2rain.model.nexus.dto.ModelServiceProfileDto;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.vo.ModelCapabilityVo;
import com.g2rain.model.nexus.vo.ModelServiceDetailVO;
import com.g2rain.model.nexus.vo.ModelServiceOptionVo;
import com.g2rain.model.nexus.vo.ModelServiceProfileVo;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 模型服务配置转换器
 * 用于Po、Vo、Dto之间的相互转换
 * 表名: model_service_profile
 *
 * @author G2rain Generator
 */
@Mapper(uses = {CommonConverter.class, ModelServiceCatalogConverter.class})
public interface ModelServiceProfileConverter {

    /**
     * 单例实例，通过 {@link Mappers#getMapper(Class)} 获取 MapStruct 自动生成的实现。
     */
    ModelServiceProfileConverter INSTANCE = Mappers.getMapper(ModelServiceProfileConverter.class);

    /**
     * Po -> Vo
     * 自动将 createTime 和 updateTime 从 {@link LocalDateTime} 转换为 {@link String}
     */
    @Mapping(target = "extraBody", source = "extraBody", qualifiedByName = "mapFromJson")
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "localDateTimeToString")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "localDateTimeToString")
    ModelServiceProfileVo po2vo(ModelServiceProfilePo po);

    /**
     * DetailPo -> DetailVO
     * 自动将 createTime 和 updateTime 从 {@link LocalDateTime} 转换为 {@link String}
     * apiKey 不落 VO，仅映射是否已配置
     */
    @Mapping(target = "apiKeyConfigured", source = "apiKey", qualifiedByName = "apiKeyToConfigured")
    @Mapping(target = "extraBody", source = "extraBody", qualifiedByName = "mapFromJson")
    @Mapping(target = "catalogExtraBody", source = "catalogExtraBody", qualifiedByName = "mapFromJson")
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "localDateTimeToString")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "localDateTimeToString")
    ModelServiceDetailVO po2detailVo(ModelServiceDetailPo po);

    /**
     * DetailPo → 内部调用端点（含 apiKey，不对外返回）；可调默认按「配置优先、其次目录」合并。
     */
    default ModelEndpoint po2endpoint(ModelServiceDetailPo po) {
        if (Objects.isNull(po)) {
            return null;
        }
        Map<String, Object> extraBody = mergeExtraBody(po.getCatalogExtraBody(), po.getExtraBody());
        return new ModelEndpoint(
            po.getId(),
            po.getCatalogId(),
            po.getProtocol(),
            po.getProvider(),
            po.getBaseUrl(),
            po.getApiKey(),
            po.getModelName(),
            Boolean.TRUE.equals(po.getDefaultFlag()),
            Objects.requireNonNullElse(po.getCatalogVersion(), 0),
            firstNonNull(po.getContextWindow(), po.getCatalogContextWindow()),
            firstNonNull(po.getMaxTokens(), po.getCatalogMaxTokens()),
            extraBody
        );
    }

    /**
     * DetailPo → 能力视图（可调默认已合并）。
     */
    default ModelCapabilityVo po2capability(ModelServiceDetailPo po) {
        if (Objects.isNull(po)) {
            return null;
        }
        ModelCapabilityVo vo = new ModelCapabilityVo();
        vo.setModelName(po.getModelName());
        vo.setDefaultFlag(po.getDefaultFlag());
        vo.setVision(po.getVision());
        vo.setVideo(po.getVideo());
        vo.setToolCalling(po.getToolCalling());
        vo.setReasoning(po.getReasoning());
        vo.setContextWindow(firstNonNull(po.getContextWindow(), po.getCatalogContextWindow()));
        vo.setMaxTokens(firstNonNull(po.getMaxTokens(), po.getCatalogMaxTokens()));
        return vo;
    }

    /**
     * 配置优先，其次目录；两边都空返回 {@code null}。
     */
    default Integer firstNonNull(Integer profile, Integer catalog) {
        return Objects.nonNull(profile) ? profile : catalog;
    }

    /**
     * DetailPo → 下拉选项（仅 id + modelName）
     */
    ModelServiceOptionVo po2option(ModelServiceDetailPo po);

    /**
     * Dto -> Po
     * 自动将 createTime 和 updateTime 从 {@link String} 转换为 {@link LocalDateTime}
     * 忽略 version 字段
     * 忽略 deleteFlag 字段
     */
    @BeanMapping(ignoreUnmappedSourceProperties = {
        "modelName", "provider", "protocol", "baseUrl", "apiKey",
        "vision", "video", "toolCalling", "reasoning"
    })
    @Mapping(target = "version", ignore = true)
    @Mapping(target = "deleteFlag", ignore = true)
    @Mapping(target = "modelType", ignore = true)
    @Mapping(target = "defaultFlag", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "extraBody", source = "extraBody", qualifiedByName = "mapToJson")
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "stringToLocalDateTime")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "stringToLocalDateTime")
    ModelServiceProfilePo dto2po(ModelServiceProfileDto dto);

    /**
     * 按顶层 key 合并：先目录，再配置（同名配置覆盖）。
     *
     * @param catalogJson 目录 extra_body
     * @param profileJson 配置 extra_body
     * @return 合并结果；两边都空为 {@code null}
     */
    default Map<String, Object> mergeExtraBody(String catalogJson, String profileJson) {
        Map<String, Object> catalog = ModelServiceCatalogConverter.INSTANCE.mapFromJson(catalogJson);
        Map<String, Object> profile = ModelServiceCatalogConverter.INSTANCE.mapFromJson(profileJson);
        if (Objects.isNull(catalog) && Objects.isNull(profile)) {
            return null;
        }
        Map<String, Object> merged = new LinkedHashMap<>();
        if (Objects.nonNull(catalog)) {
            merged.putAll(catalog);
        }
        if (Objects.nonNull(profile)) {
            merged.putAll(profile);
        }
        return merged;
    }
}
