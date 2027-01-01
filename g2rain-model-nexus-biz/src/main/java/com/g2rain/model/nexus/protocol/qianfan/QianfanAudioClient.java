package com.g2rain.model.nexus.protocol.qianfan;


import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.json.JsonCodec;
import com.g2rain.common.json.JsonCodecFactory;
import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.enums.NexusErrorCode;
import com.g2rain.model.nexus.protocol.AudioTranscriber;
import com.g2rain.model.nexus.protocol.ClientHandle;
import com.g2rain.model.nexus.protocol.ModelEndpoint;
import com.g2rain.model.nexus.protocol.ModelProtocolSupport;
import com.g2rain.model.nexus.vo.TranscriptionResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 百度千帆语音识别客户端：对接“音频文件转写极速版”，一次 HTTP 请求提交整段音频并同步返回文本。
 * <p>
 * 服务地址为 {@code https://aip.baidubce.com}，与图片、视频使用的千帆推理服务地址不同。
 * 响应体中 {@code error_code} 非 0 时按错误码归类；非 2xx 由 {@code UpstreamException} 归类。
 * </p>
 *
 * @author alpha
 * @since 2027/1/1
 */
@Component
public class QianfanAudioClient implements AudioTranscriber<RestClient> {

    private static final JsonCodec JSON = JsonCodecFactory.instance();

    /**
     * 音频文件转写极速版接口路径。
     */
    private static final String PATH_TOP_SPEED = "/rest/2.0/speech/publiccloudspeech/v1/asr/topspeed";

    /**
     * 请求声明的音频采样率（Hz）；接口目前只支持 16000。
     */
    private static final int SAMPLE_RATE = 16000;

    /**
     * 接口返回的时长单位是毫秒，响应用秒。
     */
    private static final double MILLIS_PER_SECOND = 1000D;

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
     * 创建调用语音识别接口的 HTTP 客户端，以 Bearer 方式携带 API Key。
     *
     * @param endpoint 已启用的模型接入端点；{@code baseUrl} 应为 {@code https://aip.baidubce.com}
     * @param timeout  连接与读取超时
     * @return 客户端句柄；无需释放资源，{@code release} 为空操作
     */
    @Override
    public ClientHandle<RestClient> createClient(ModelEndpoint endpoint, Duration timeout) {
        String baseUrl = ModelProtocolSupport.normalizeBaseUrl(endpoint.baseUrl());
        return new ClientHandle<>(
            ModelProtocolSupport.createBearerRestClient(baseUrl, endpoint.apiKey(), timeout), () -> {
        });
    }

    /**
     * 提交整段音频并同步返回全文。
     * <p>
     * 音频以 Base64 放入请求体；只要全文，不要分句与时间戳。
     * 端点 {@code extraBody} 可调整文本顺滑、敏感词过滤等可选参数，不能覆盖采样率、模型名和音频。
     * </p>
     *
     * @param client   已创建的 HTTP 客户端
     * @param endpoint 接入端点
     * @param audio    音频文件内容，采样率须为 16 kHz
     * @return 识别文本与音频时长；没有识别结果时文本为空串
     * @throws BusinessException 响应带非 0 错误码，或响应体为空、无法解析
     */
    @Override
    public TranscriptionResponse transcribe(RestClient client, ModelEndpoint endpoint, byte[] audio) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rate", SAMPLE_RATE);
        // 调用方标识：按模型配置区分，不上送用户标识
        body.put("cuid", "g2rain-" + endpoint.profileId());
        body.put("model", endpoint.modelName());
        body.put("speech", Base64.getEncoder().encodeToString(audio));
        Map<String, Object> extraBody = endpoint.extraBody();
        if (Objects.nonNull(extraBody)) {
            extraBody.forEach(body::putIfAbsent);
        }
        // 以下为缺省值，extraBody 已给出时不覆盖：只返回全文；开启文本顺滑（标点、数字格式、口语过滤）
        body.putIfAbsent("enable_detail", 0);
        body.putIfAbsent("smooth_text", 1);

        String raw = client.post().uri(PATH_TOP_SPEED).body(JSON.obj2str(body)).retrieve().body(String.class);
        QianfanTranscriptionWireResponse wire = decode(endpoint, raw);
        Integer errorCode = wire.errorCode();
        if (Objects.nonNull(errorCode) && errorCode != 0) {
            throw new BusinessException(errorCodeOf(errorCode), endpoint.provider(),
                errorCode + " " + Strings.defaultIfBlank(wire.errorMessage(), ""));
        }

        TranscriptionResponse response = new TranscriptionResponse();
        response.setText(Objects.isNull(wire.result()) ? "" : String.join("", wire.result()).trim());
        if (Objects.nonNull(wire.audioDuration())) {
            response.setDuration(wire.audioDuration() / MILLIS_PER_SECOND);
        }
        return response;
    }

    /**
     * 按百度开放平台通用错误码选择 nexus 错误码；不在表内的按上游拒绝请求处理。
     *
     * @param errorCode 响应中的 {@code error_code}，非 0
     * @return nexus 错误码
     */
    private static NexusErrorCode errorCodeOf(int errorCode) {
        return switch (errorCode) {
            // 无接口权限、令牌无效或过期
            case 6, 100, 110, 111 -> NexusErrorCode.UPSTREAM_AUTH;
            // 日调用量、总调用量超限
            case 17, 19 -> NexusErrorCode.UPSTREAM_QUOTA;
            // 集群、QPS 超限
            case 4, 18 -> NexusErrorCode.UPSTREAM_RATE_LIMITED;
            // 服务端内部错误
            case 1, 2 -> NexusErrorCode.UPSTREAM_FAILED;
            default -> NexusErrorCode.UPSTREAM_REJECTED;
        };
    }

    /**
     * 解码响应体；为空或不是合法 JSON 时按上游响应不合规处理。
     *
     * @param endpoint 接入端点，取供应商名用于报错
     * @param raw      响应体原文；可空
     * @return 解码后的报文
     */
    private static QianfanTranscriptionWireResponse decode(ModelEndpoint endpoint, @Nullable String raw) {
        QianfanTranscriptionWireResponse wire = null;
        if (Strings.isNotBlank(raw)) {
            try {
                wire = JSON.str2obj(raw, QianfanTranscriptionWireResponse.class);
            } catch (RuntimeException ex) {
                throw new BusinessException(NexusErrorCode.UPSTREAM_INVALID_RESPONSE, ex,
                    endpoint.provider(), "响应体无法解析");
            }
        }
        if (Objects.isNull(wire)) {
            throw new BusinessException(NexusErrorCode.UPSTREAM_INVALID_RESPONSE, endpoint.provider(), "响应体为空");
        }
        return wire;
    }
}
