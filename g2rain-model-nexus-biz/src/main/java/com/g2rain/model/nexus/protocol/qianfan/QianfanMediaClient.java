package com.g2rain.model.nexus.protocol.qianfan;


import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.utils.Asserts;
import com.g2rain.common.utils.Collections;
import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.dto.ImageGenerationRequest;
import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.enums.VideoImageRole;
import com.g2rain.model.nexus.protocol.ClientHandle;
import com.g2rain.model.nexus.protocol.ImageGenerator;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.ModelProtocolSupport;
import com.g2rain.model.nexus.protocol.VideoGenerator;
import com.g2rain.model.nexus.support.SupportConstants;
import com.g2rain.model.nexus.vo.ImageGenerationResponse;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 百度千帆媒体客户端：图片生成 / 编辑与视频生成。
 * <p>
 * 千帆官方 Java SDK 未覆盖 V2 图片与视频接口，因此直接用 {@link RestClient} 调用；
 * 非 2xx 由 {@code UpstreamException} 按状态码与厂商错误码归类。
 * 端点 {@code extraBody} 会并入请求体，只补请求没有给出的顶层字段。
 * </p>
 *
 * @author alpha
 * @since 2026/12/26
 */
@Component
public class QianfanMediaClient implements ImageGenerator<RestClient>, VideoGenerator<RestClient> {

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    private static final String PATH_IMAGE_GENERATIONS = "/v2/images/generations";

    /**
     * ERNIE-Image 系列使用独立路径。
     */
    private static final String PATH_ERNIE_IMAGE_GENERATIONS = "/v2/ernie-image/images/generations";

    /**
     * 蒸汽机 Air-Image 使用独立路径。
     */
    private static final String PATH_MUSESTEAMER_IMAGE_GENERATIONS = "/v2/musesteamer/images/generations";

    private static final String PATH_IMAGE_EDITS = "/v2/images/edits";

    private static final String MODEL_PREFIX_ERNIE_IMAGE = "ernie-image";

    private static final String MODEL_PREFIX_MUSESTEAMER = "musesteamer-";

    private static final String MODEL_ERNIE_IRAG_EDIT = "ernie-irag-edit";

    /**
     * 图片编辑模型名中的标记，如 {@code qwen-image-edit}。
     */
    private static final String MODEL_MARK_EDIT = "-edit";

    /**
     * OpenAI 兼容对话接口的根路径；目录里若按对话模型的习惯填到这一层则去掉。
     */
    private static final String BASE_URL_SUFFIX_V2 = "/v2";

    private static final String TYPE_IMAGE_URL = "image_url";

    /**
     * Qianfan-Video-V4 的必填项缺省值，可由 {@code extraBody} 覆盖。
     */
    private static final int V4_DEFAULT_DURATION = 5;

    private static final String V4_DEFAULT_RESOLUTION = "768P";

    private static final String V4_DEFAULT_RATIO = "16:9";

    /**
     * 返回本实现所对接的协议枚举。
     * <p>
     * 固定为 {@link ModelProtocol#QIANFAN}，须与存库 {@code protocol} 一致，供注册表按协议路由。
     * </p>
     *
     * @return {@link ModelProtocol#QIANFAN}
     */
    @Override
    public ModelProtocol protocol() {
        return ModelProtocol.QIANFAN;
    }

    /**
     * 创建千帆推理服务的 HTTP 客户端，以 Bearer 方式携带 API Key。
     *
     * @param endpoint 已启用的模型接入端点；{@code baseUrl} 末尾带不带 {@code /v2} 均可
     * @param timeout  连接与读取超时
     * @return 客户端句柄；无需释放资源，{@code release} 为空操作
     */
    @Override
    public ClientHandle<RestClient> createClient(ModelEndpoint endpoint, Duration timeout) {
        String baseUrl = ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl());
        if (Strings.isNotBlank(baseUrl) && baseUrl.endsWith(BASE_URL_SUFFIX_V2)) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - BASE_URL_SUFFIX_V2.length());
        }
        return new ClientHandle<>(
            ModelProtocolSupport.createBearerRestClient(baseUrl, endpoint.apiKey(), timeout), () -> {
        });
    }

    /**
     * 按模型名选择文生图或图片编辑接口并生成图片。
     * <p>
     * 千帆只返回图片地址，不支持 {@code b64_json}，{@code response_format} 不下发。
     * </p>
     *
     * @param client   已创建的 HTTP 客户端
     * @param endpoint 接入端点
     * @param request  图片生成请求
     * @return 图片生成响应；没有结果时 {@code data} 为空列表
     * @throws BusinessException 非编辑模型带了参考图，或响应体不合规
     */
    @Override
    public ImageGenerationResponse generate(RestClient client, ModelEndpoint endpoint, ImageGenerationRequest request) {
        String model = endpoint.modelName().trim().toLowerCase(Locale.ROOT);
        boolean editModel = model.contains(MODEL_MARK_EDIT);
        List<String> images = request.getImages();
        boolean hasImages = Collections.isNotEmpty(images);
        // 只有编辑模型接受参考图；忽略参考图会得到与预期无关的图片，直接报错
        if (hasImages && !editModel) {
            throw new BusinessException(NexusErrorCode.MODEL_INPUT_UNSUPPORTED, TYPE_IMAGE_URL);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", endpoint.modelName());
        body.put("prompt", request.getPrompt());
        if (hasImages) {
            // 单图传字符串；多图传数组（仅 qwen-image-edit 支持）
            body.put("image", images.size() == 1 ? images.getFirst() : images);
        }
        if (Strings.isNotBlank(request.getSize())) {
            body.put("size", request.getSize().trim());
        }
        Integer n = request.getN();
        if (Objects.nonNull(n) && n > 1) {
            body.put("n", n);
        }
        mergeExtraBody(body, endpoint);
        if (model.startsWith(MODEL_ERNIE_IRAG_EDIT)) {
            // 没有蒙版时只能做变化（variation）；重绘、擦除需要蒙版，由 extraBody 指定
            body.putIfAbsent("feature", "variation");
        }

        String path = PATH_IMAGE_GENERATIONS;
        if (editModel) {
            path = PATH_IMAGE_EDITS;
        } else if (model.startsWith(MODEL_PREFIX_ERNIE_IMAGE)) {
            path = PATH_ERNIE_IMAGE_GENERATIONS;
        } else if (model.startsWith(MODEL_PREFIX_MUSESTEAMER)) {
            path = PATH_MUSESTEAMER_IMAGE_GENERATIONS;
        }
        // 响应与 OpenAI 图片接口同构，直接解码
        ImageGenerationResponse response = decode(endpoint, post(client, path, body), ImageGenerationResponse.class);
        if (Objects.isNull(response.getData())) {
            response.setData(List.of());
        }
        return response;
    }

    /**
     * 按模型对应的接口提交视频生成任务。
     *
     * @param client   已创建的 HTTP 客户端
     * @param endpoint 接入端点
     * @param request  视频生成请求
     * @return 含千帆任务 ID 的响应，状态固定为排队中
     * @throws BusinessException 模型不支持视频生成、缺少必需的参考图，或上游拒绝
     */
    @Override
    public VideoGenerationResponse submit(RestClient client, ModelEndpoint endpoint, VideoGenerationRequest request) {
        QianfanVideoRoute route = requireRoute(endpoint);
        // 缺图时上游只返回笼统的参数错误，这里提前说明原因
        if (route.imageRequired() && Collections.isEmpty(request.getImages())) {
            throw new BusinessException(NexusErrorCode.PARAM_INVALID,
                "images（模型 " + endpoint.modelName() + " 不支持纯文字生成视频，至少需要 1 张参考图）");
        }
        QianfanVideoWireResponse wire = decode(endpoint,
            post(client, route.submitPath(), videoBody(route, endpoint, request)), QianfanVideoWireResponse.class);
        requireSuccess(endpoint, wire);

        String taskId = Objects.nonNull(wire.data()) ? wire.data().taskId() : wire.taskId();
        if (Strings.isBlank(taskId)) {
            throw invalidResponse(endpoint, "缺少 task_id");
        }
        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId(taskId);
        response.setStatus(SupportConstants.VIDEO_STATUS_QUEUED);
        return response;
    }

    /**
     * 查询视频生成任务。
     *
     * @param client   已创建的 HTTP 客户端
     * @param endpoint 接入端点
     * @param taskId   千帆任务 ID
     * @return 最新状态；完成时含下载地址，失败时含错误信息
     * @throws BusinessException 模型不支持视频生成、上游拒绝，或响应体不合规
     */
    @Override
    public VideoGenerationResponse query(RestClient client, ModelEndpoint endpoint, String taskId) {
        QianfanVideoRoute route = requireRoute(endpoint);
        String raw = client.get()
            .uri(route.queryPath() + "?task_id={taskId}", taskId)
            .retrieve()
            .body(String.class);
        QianfanVideoWireResponse wire = decode(endpoint, raw, QianfanVideoWireResponse.class);
        requireSuccess(endpoint, wire);

        VideoGenerationResponse response = new VideoGenerationResponse();
        response.setId(taskId);
        if (route == QianfanVideoRoute.QIANFAN_VIDEO_V4) {
            QianfanVideoWireResponse.Task task = wire.task();
            if (Objects.isNull(task)) {
                throw invalidResponse(endpoint, "缺少 task");
            }
            response.setStatus(mapVideoStatus(task.status()));
            if (Objects.nonNull(task.content())) {
                response.setUrl(task.content().url());
            }
            if (Objects.nonNull(task.error())) {
                response.setError(task.error().message());
            }
            return response;
        }
        response.setStatus(mapVideoStatus(wire.status()));
        if (Objects.nonNull(wire.content())) {
            response.setUrl(wire.content().videoUrl());
        }
        if (Objects.nonNull(wire.error())) {
            response.setError(Strings.blankToNull(wire.error().path("message").asString("")));
        }
        return response;
    }

    /**
     * 组装视频提交请求体。
     */
    private static Map<String, Object> videoBody(QianfanVideoRoute route, ModelEndpoint endpoint,
                                                 VideoGenerationRequest request) {
        List<Map<String, Object>> content = new ArrayList<>();
        content.add(Map.of("type", "text", "text", request.getPrompt()));
        boolean hasImages = Collections.isNotEmpty(request.getImages());
        if (hasImages) {
            String role = request.getImageRole() == VideoImageRole.REFERENCE
                ? route.referenceRole() : route.firstFrameRole();
            for (String image : request.getImages()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", TYPE_IMAGE_URL);
                item.put(TYPE_IMAGE_URL, Map.of("url", image));
                if (Objects.nonNull(role)) {
                    item.put("role", role);
                }
                content.add(item);
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", endpoint.modelName());
        body.put("content", content);
        Long duration = ModelProtocolSupport.parseSeconds(request.getSeconds());
        if (Objects.nonNull(duration)) {
            body.put("duration", duration);
        }
        String ratio = ModelProtocolSupport.resolveVideoRatio(request.getSize());
        // 蒸汽机的画面比例由输入图片决定，没有 ratio 参数
        if (Objects.nonNull(ratio) && route != QianfanVideoRoute.MUSESTEAMER) {
            body.put("ratio", ratio);
        }
        mergeExtraBody(body, endpoint);
        if (route == QianfanVideoRoute.QIANFAN_VIDEO_V4) {
            body.putIfAbsent("duration", V4_DEFAULT_DURATION);
            body.putIfAbsent("resolution", V4_DEFAULT_RESOLUTION);
            // 文生视频必须给出具体比例；带图时由上游按图片自适应
            if (!hasImages) {
                body.putIfAbsent("ratio", V4_DEFAULT_RATIO);
            }
        }
        return body;
    }

    /**
     * 千帆任务状态 → OpenAI Videos 状态；空白视为排队中，未知状态与取消视为失败。
     */
    static String mapVideoStatus(@Nullable String status) {
        if (Strings.isBlank(status)) {
            return SupportConstants.VIDEO_STATUS_QUEUED;
        }
        return switch (status.trim().toLowerCase(Locale.ROOT)) {
            case "pending", "submitted", "queued" -> SupportConstants.VIDEO_STATUS_QUEUED;
            case "running", "processing" -> SupportConstants.VIDEO_STATUS_IN_PROGRESS;
            case "succeeded" -> SupportConstants.VIDEO_STATUS_COMPLETED;
            default -> SupportConstants.VIDEO_STATUS_FAILED;
        };
    }

    /**
     * 端点附加参数并入请求体，不覆盖已有字段。
     */
    private static void mergeExtraBody(Map<String, Object> body, ModelEndpoint endpoint) {
        Map<String, Object> extraBody = endpoint.extraBody();
        if (Objects.nonNull(extraBody)) {
            extraBody.forEach(body::putIfAbsent);
        }
    }

    private static QianfanVideoRoute requireRoute(ModelEndpoint endpoint) {
        QianfanVideoRoute route = QianfanVideoRoute.of(endpoint.modelName());
        Asserts.notNull(route, NexusErrorCode.VIDEO_UNSUPPORTED,
            ModelProtocol.QIANFAN.name() + ":" + endpoint.modelName());
        return route;
    }

    private static @Nullable String post(RestClient client, String path, Map<String, Object> body) {
        return client.post().uri(path).body(JSON.obj2str(body)).retrieve().body(String.class);
    }

    /**
     * 解码响应体；空或格式不符按上游响应不合规处理。
     */
    private static <T> T decode(ModelEndpoint endpoint, @Nullable String raw, Class<T> type) {
        if (Strings.isBlank(raw)) {
            throw invalidResponse(endpoint, "响应体为空");
        }
        T value;
        try {
            value = JSON.str2obj(raw, type);
        } catch (RuntimeException ex) {
            throw new BusinessException(NexusErrorCode.UPSTREAM_INVALID_RESPONSE, ex,
                endpoint.provider(), "响应体无法解析");
        }
        if (Objects.isNull(value)) {
            throw invalidResponse(endpoint, "响应体为空");
        }
        return value;
    }

    /**
     * HTTP 200 但业务码非 0（Qianfan-Video 系列）：按上游拒绝处理。
     */
    private static void requireSuccess(ModelEndpoint endpoint, QianfanVideoWireResponse wire) {
        if (Strings.isNotBlank(wire.code()) && !"0".equals(wire.code())) {
            throw new BusinessException(NexusErrorCode.UPSTREAM_REJECTED, endpoint.provider(),
                Strings.defaultIfBlank(wire.message(), wire.code()));
        }
    }

    private static BusinessException invalidResponse(ModelEndpoint endpoint, String message) {
        return new BusinessException(NexusErrorCode.UPSTREAM_INVALID_RESPONSE, endpoint.provider(), message);
    }
}
