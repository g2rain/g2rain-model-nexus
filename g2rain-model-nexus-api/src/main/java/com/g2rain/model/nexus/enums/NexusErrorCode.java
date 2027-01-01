package com.g2rain.model.nexus.enums;

import com.g2rain.common.exception.ErrorCode;
import com.g2rain.common.exception.ErrorKind;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 模型网关业务错误码。
 * <p>
 * 实现平台 {@link ErrorCode}，用于协议不支持、Embedding / Rerank 未接入、
 * 工具不可在网关执行等场景的明确失败语义。
 *
 * @author alpha
 * @since 2026/7/20
 */
@Schema(description = "模型网关错误码")
public enum NexusErrorCode implements ErrorCode {

    @Schema(description = "模型配置未启用")
    MODEL_INACTIVE("model_nexus.40001", ErrorKind.FAILED_PRECONDITION, "模型配置未启用：{0:model}"),

    @Schema(description = "模型协议不受支持")
    PROTOCOL_UNSUPPORTED("model_nexus.40002", ErrorKind.FAILED_PRECONDITION, "模型协议不受支持：{0:protocol}"),

    @Schema(description = "协议不支持 Embedding")
    EMBEDDING_UNSUPPORTED("model_nexus.40003", ErrorKind.FAILED_PRECONDITION, "协议 [{0:protocol}] 不支持 Embedding"),

    @Schema(description = "Tool 不可在 model-nexus 执行")
    TOOL_EXECUTION_UNSUPPORTED("model_nexus.40004", ErrorKind.INVALID_ARGUMENT, "Tool [{0:tool}] 不可在 model-nexus 执行"),

    @Schema(description = "机构下模型名称已存在")
    MODEL_NAME_DUPLICATE("model_nexus.40005", ErrorKind.CONFLICT, "同一机构下模型名称已存在：{0:modelName}"),

    @Schema(description = "参数无效")
    PARAM_INVALID("model_nexus.40006", ErrorKind.INVALID_ARGUMENT, "参数无效：{0:param}"),

    @Schema(description = "协议不支持 Rerank")
    RERANK_UNSUPPORTED("model_nexus.40007", ErrorKind.FAILED_PRECONDITION, "协议 [{0:protocol}] 不支持 Rerank"),

    @Schema(description = "模型目录仍被配置引用，不可删除")
    CATALOG_IN_USE("model_nexus.40008", ErrorKind.CONFLICT, "模型目录仍被模型配置引用，不可删除：{0:catalogId}"),

    @Schema(description = "非运营公司不可删除模型广场目录")
    CATALOG_MARKET_DELETE_DENIED("model_nexus.40009", ErrorKind.PERMISSION_DENIED, "非运营公司不可删除模型广场目录"),

    @Schema(description = "默认模型配置不可删除或禁用")
    DEFAULT_PROFILE_LOCKED("model_nexus.40010", ErrorKind.CONFLICT, "默认模型配置不可删除或禁用，请先切换默认：{0:id}"),

    @Schema(description = "模型服务拒绝了请求")
    UPSTREAM_REJECTED("model_nexus.40011", ErrorKind.INVALID_ARGUMENT, "模型服务 {0:provider} 拒绝了请求：{1:message}"),

    @Schema(description = "输入超过模型上下文长度")
    UPSTREAM_CONTEXT_OVERFLOW("model_nexus.40012", ErrorKind.INVALID_ARGUMENT, "模型服务 {0:provider} 拒绝了请求：输入超过了模型的上下文长度。{1:message}"),

    @Schema(description = "没有可用的支持所需能力的模型")
    MODEL_CAPABILITY_MISSING("model_nexus.40013", ErrorKind.FAILED_PRECONDITION, "没有可用的支持 {0:capability} 的模型"),

    @Schema(description = "所选模型不支持该输入")
    MODEL_INPUT_UNSUPPORTED("model_nexus.40014", ErrorKind.FAILED_PRECONDITION, "模型不支持该输入：{0:input}"),

    @Schema(description = "协议不支持图片生成")
    IMAGE_UNSUPPORTED("model_nexus.40015", ErrorKind.FAILED_PRECONDITION, "协议 [{0:protocol}] 不支持图片生成"),

    @Schema(description = "协议不支持视频生成")
    VIDEO_UNSUPPORTED("model_nexus.40016", ErrorKind.FAILED_PRECONDITION, "协议 [{0:protocol}] 不支持视频生成"),

    @Schema(description = "协议不支持语音识别")
    ASR_UNSUPPORTED("model_nexus.40017", ErrorKind.FAILED_PRECONDITION, "协议 [{0:protocol}] 不支持语音识别"),

    @Schema(description = "模型服务认证失败")
    UPSTREAM_AUTH("model_nexus.40101", ErrorKind.UNAUTHENTICATED, "模型服务 {0:provider} 认证失败，请检查模型配置中的访问密钥：{1:message}"),

    @Schema(description = "模型服务找不到所请求的模型或资源")
    UPSTREAM_NOT_FOUND("model_nexus.40401", ErrorKind.NOT_FOUND, "模型服务 {0:provider} 找不到所请求的模型或资源：{1:message}"),

    @Schema(description = "模型服务额度不足")
    UPSTREAM_QUOTA("model_nexus.42901", ErrorKind.QUOTA_EXCEEDED, "模型服务 {0:provider} 额度不足：{1:message}"),

    @Schema(description = "模型服务请求过于频繁")
    UPSTREAM_RATE_LIMITED("model_nexus.42902", ErrorKind.RATE_LIMITED, "模型服务 {0:provider} 请求过于频繁：{1:message}"),

    @Schema(description = "模型服务调用失败")
    UPSTREAM_FAILED("model_nexus.50201", ErrorKind.UPSTREAM_FAILED, "模型服务 {0:provider} 调用失败：{1:message}"),

    @Schema(description = "模型服务返回的响应不符合协议")
    UPSTREAM_INVALID_RESPONSE("model_nexus.50202", ErrorKind.INTERNAL, "模型服务 {0:provider} 返回的响应不符合协议：{1:message}"),

    @Schema(description = "模型服务响应超时")
    UPSTREAM_TIMEOUT("model_nexus.50401", ErrorKind.TIMEOUT, "模型服务 {0:provider} 响应超时：{1:message}");

    private final String code;

    private final ErrorKind kind;

    private final String messageTemplate;

    NexusErrorCode(String code, ErrorKind kind, String messageTemplate) {
        this.code = code;
        this.kind = kind;
        this.messageTemplate = messageTemplate;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }

    @Override
    public String messageTemplate() {
        return messageTemplate;
    }
}
