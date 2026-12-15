package com.g2rain.model.nexus.protocol;

/**
 * 上游模型客户端句柄：持有可调用模型与对应的资源释放逻辑。
 *
 * @param <T>     模型类型（Chat / Embedding / Rerank）
 * @param model   可调用的模型实例
 * @param release 关闭本次建出的 SDK 客户端；无资源可为空操作
 * @author alpha
 * @since 2026/12/15
 */
public record ClientHandle<T>(T model, AutoCloseable release) {

}
