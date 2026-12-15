package com.g2rain.model.nexus.vo;


import com.g2rain.common.json.AdminCompanyCondition;
import com.g2rain.common.json.ConditionalJsonIgnore;
import com.g2rain.common.model.BaseVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

/**
 * @author alpha
 * @since 2026/8/1
 */
@Setter
@Getter
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@Schema(description = "模型服务明细 VO")
public class ModelServiceDetailVO extends BaseVo {

    /**
     * 机构标识
     */
    @Schema(description = "机构标识")
    private Long organId;

    /**
     * 模型服务目录标识
     */
    @Schema(description = "模型服务目录标识")
    private Long catalogId;

    /**
     * 展示名称
     */
    @Schema(description = "展示名称")
    private String displayName;

    /**
     * 对话可选
     */
    @Schema(description = "对话可选")
    private Boolean selectable;

    /**
     * 默认标识（同机构同类型唯一）
     */
    @Schema(description = "默认标识")
    private Boolean defaultFlag;

    /**
     * 模型调用标识
     */
    @Schema(description = "模型调用标识")
    private String modelName;

    /**
     * 模型类型[LLM,VECTOR,RERANK]
     */
    @Schema(description = "模型类型[LLM,VECTOR,RERANK]")
    private String modelType;

    /**
     * 资源类型[MARKET:模型广场资源,CUSTOM:自定义资源]
     */
    @Schema(description = "资源类型[MARKET:模型广场资源,CUSTOM:自定义资源]")
    private String resourceType;

    /**
     * 模型供应商
     */
    @Schema(description = "模型供应商")
    private String provider;

    /**
     * 模型协议类型
     */
    @Schema(description = "模型协议类型")
    private String protocol;

    /**
     * 模型服务地址
     */
    @Schema(description = "模型服务地址")
    private String baseUrl;

    /**
     * 是否已配置访问密钥（不回传明文）
     */
    @Schema(description = "是否已配置访问密钥")
    private Boolean apiKeyConfigured;

    /**
     * 最大输出 token 数（配置）
     */
    @Schema(description = "最大输出 token 数")
    private Integer maxTokens;

    /**
     * 上下文窗口 token 数（配置）
     */
    @Schema(description = "上下文窗口 token 数")
    private Integer contextWindow;

    /**
     * 附加请求参数（配置，JSON 对象）
     */
    @Schema(description = "附加请求参数（JSON 对象）")
    private Map<String, Object> extraBody;

    /**
     * 支持图片输入（目录）
     */
    @Schema(description = "支持图片输入[0:否,1:是]")
    private Boolean vision;

    /**
     * 支持视频输入（目录）
     */
    @Schema(description = "支持视频输入[0:否,1:是]")
    private Boolean video;

    /**
     * 支持函数调用（目录）
     */
    @Schema(description = "支持函数调用[0:否,1:是]")
    private Boolean toolCalling;

    /**
     * 推理模型（目录）
     */
    @Schema(description = "推理模型[0:否,1:是]")
    private Boolean reasoning;

    /**
     * 最大输出 token 数（目录）
     */
    @Schema(description = "目录最大输出 token 数")
    private Integer catalogMaxTokens;

    /**
     * 上下文窗口 token 数（目录）
     */
    @Schema(description = "目录上下文窗口 token 数")
    private Integer catalogContextWindow;

    /**
     * 附加请求参数（目录，JSON 对象）
     */
    @Schema(description = "目录附加请求参数（JSON 对象）")
    private Map<String, Object> catalogExtraBody;

    /**
     * 状态[ACTIVE:启用, INACTIVE:禁用]
     */
    @Schema(description = "状态[ACTIVE:启用, INACTIVE:禁用]")
    private String status;

    /**
     * 模型说明
     */
    @Schema(description = "模型说明")
    private String description;

    /**
     * 删除标识[0:未删除, 1:已删除]
     */
    @Schema(description = "删除标识（0 未删除，1 已删除）", example = "false")
    @ConditionalJsonIgnore(adminCompany = AdminCompanyCondition.TRUE)
    private Boolean deleteFlag;
}
