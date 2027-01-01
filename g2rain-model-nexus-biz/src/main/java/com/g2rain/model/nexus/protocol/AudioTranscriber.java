package com.g2rain.model.nexus.protocol;


import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.vo.TranscriptionResponse;

import java.time.Duration;

/**
 * 语音识别协议策略：整段音频一次提交，同步返回文本。
 * <p>
 * 每种 {@link ModelProtocol} 对应一个实现，由 {@link ModelClientRegistry} 按协议路由。
 *
 * @param <C> 厂商 SDK 客户端类型
 * @author alpha
 * @since 2027/1/1
 */
public interface AudioTranscriber<C> {

    /**
     * 本实现对接的协议。
     *
     * @return 协议枚举
     */
    ModelProtocol protocol();

    /**
     * 基于接入端点创建厂商客户端。
     *
     * @param endpoint 已启用的模型接入端点
     * @param timeout  请求超时
     * @return 客户端句柄（含释放逻辑）
     */
    ClientHandle<C> createClient(ModelEndpoint endpoint, Duration timeout);

    /**
     * 识别一段音频。
     *
     * @param client   已创建的厂商客户端
     * @param endpoint 接入端点
     * @param audio    音频文件内容
     * @return 识别响应
     */
    TranscriptionResponse transcribe(C client, ModelEndpoint endpoint, byte[] audio);
}
