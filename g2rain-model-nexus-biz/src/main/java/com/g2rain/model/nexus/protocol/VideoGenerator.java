package com.g2rain.model.nexus.protocol;


import com.g2rain.model.nexus.dto.VideoGenerationRequest;
import com.g2rain.model.nexus.enums.ModelProtocol;
import com.g2rain.model.nexus.vo.VideoGenerationResponse;

import java.time.Duration;

/**
 * 视频生成协议策略。
 * <p>
 * 每种 {@link ModelProtocol} 对应一个实现，由 {@link ModelClientRegistry} 按协议路由。
 *
 * @param <C> 厂商 SDK 客户端类型
 * @author alpha
 * @since 2026/12/17
 */
public interface VideoGenerator<C> {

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
     * 提交视频生成任务。
     *
     * @param client   已创建的厂商客户端
     * @param endpoint 接入端点
     * @param request  视频生成请求
     * @return 含厂商任务 ID 与状态的响应
     */
    VideoGenerationResponse submit(C client, ModelEndpoint endpoint, VideoGenerationRequest request);

    /**
     * 查询视频生成任务。
     *
     * @param client   已创建的厂商客户端
     * @param endpoint 接入端点
     * @param taskId   厂商任务 ID
     * @return 最新状态（完成时含下载地址）
     */
    VideoGenerationResponse query(C client, ModelEndpoint endpoint, String taskId);
}
