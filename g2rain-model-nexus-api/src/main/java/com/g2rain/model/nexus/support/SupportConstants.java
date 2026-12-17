package com.g2rain.model.nexus.support;

import com.g2rain.model.nexus.enums.ToolType;

import java.util.Map;

/**
 * 共享字面量：OpenAI 协议字段、谷雨能力头名等。
 * <p>
 * 本类禁止实例化。
 *
 * @author alpha
 * @since 2026/8/1
 */
public final class SupportConstants {

    /**
     * 视频任务状态：排队中。
     */
    public static final String VIDEO_STATUS_QUEUED = "queued";

    /**
     * 视频任务状态：生成中。
     */
    public static final String VIDEO_STATUS_IN_PROGRESS = "in_progress";

    /**
     * 视频任务状态：已完成。
     */
    public static final String VIDEO_STATUS_COMPLETED = "completed";

    /**
     * 视频任务状态：失败。
     */
    public static final String VIDEO_STATUS_FAILED = "failed";

    /**
     * 图片响应格式：返回 URL。
     */
    public static final String IMAGE_RESPONSE_FORMAT_URL = "url";

    /**
     * 图片响应格式：返回 base64。
     */
    public static final String IMAGE_RESPONSE_FORMAT_B64_JSON = "b64_json";

    /**
     * 能力声明请求头：取值 {@code vision}、{@code video}，逗号分隔。
     */
    public static final String HEADER_REQUIRE = "X-G2rain-Require";

    /**
     * 响应头：所选模型名称。
     */
    public static final String HEADER_MODEL = "X-G2rain-Model";

    /**
     * 响应头：所选模型合并后的上下文窗口。
     */
    public static final String HEADER_CONTEXT_WINDOW = "X-G2rain-Context-Window";

    /**
     * 响应头：所选模型合并后的最大输出 token。
     */
    public static final String HEADER_MAX_TOKENS = "X-G2rain-Max-Tokens";

    /**
     * 响应头：所选模型是否支持图片输入。
     */
    public static final String HEADER_VISION = "X-G2rain-Vision";

    /**
     * 响应头：所选模型是否支持视频输入。
     */
    public static final String HEADER_VIDEO = "X-G2rain-Video";

    /**
     * tool_call.function.arguments / 默认空 JSON 对象。
     */
    static final String EMPTY_JSON_OBJECT = "{}";

    /**
     * function.parameters 缺失时的空 object schema（字符串，供 Converter 等用）。
     */
    static final String EMPTY_OBJ_SCHEMA = "{\"type\":\"object\",\"properties\":{}}";

    /**
     * function.parameters 缺失时的空 object schema（对象，供 Builder 写入 DTO）。
     */
    static final Map<String, Object> EMPTY_OBJ_SCHEMA_MAP = Map.of(
        "type", "object",
        "properties", Map.of()
    );

    /**
     * OpenAI 响应顶层 object 固定值。
     */
    static final String OBJECT_CHAT_COMPLETION = "chat.completion";

    /**
     * OpenAI 流式块顶层 object 固定值。
     */
    static final String OBJECT_CHAT_COMPLETION_CHUNK = "chat.completion.chunk";

    /**
     * 流式结束标记（SSE data）。
     */
    static final String SSE_DONE = "[DONE]";

    /**
     * {@code stream_options.include_usage} 字段名。
     */
    static final String STREAM_OPTION_INCLUDE_USAGE = "include_usage";

    /**
     * 自造补全 ID 前缀。
     */
    static final String ID_PREFIX = "chatcmpl_";

    /**
     * Spring AI metadata 中 created 时间戳 key。
     */
    static final String METADATA_CREATED = "created";

    /**
     * finish_reason：正常结束。
     */
    static final String FINISH_REASON_STOP = "stop";

    /**
     * finish_reason：模型请求调用工具。
     */
    static final String FINISH_REASON_TOOL_CALLS = "tool_calls";

    /**
     * tools / tool_calls 默认 type。
     */
    static final ToolType DEFAULT_TOOL_TYPE = ToolType.FUNCTION;

    /**
     * 禁止实例化。
     */
    private SupportConstants() {

    }
}
