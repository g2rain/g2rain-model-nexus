# API 与数据约定

OpenAI 兼容入口为 `POST /v1/chat/completions`、`POST /v1/embeddings` 与 `POST /v1/audio/transcriptions`（语音识别，multipart）；模型目录、服务资料和用量记录提供管理查询及本地写入口。`/v1/**` 应使用 OpenAI 风格错误体。

模型服务目录、接入资料和用量数据的租户、逻辑删除、版本、唯一性与审计语义必须一致。生产结构变更使用增量迁移，不复用初始化 SQL。

## 目录与配置字段（能力 / 可调默认）

**`model_service_catalog`**

| 列 | 说明 |
|---|---|
| `vision` / `video` / `tool_calling` / `reasoning` | 固定能力；`model_type = LLM` 时必填，非 LLM 置空 |
| `context_window` / `max_tokens` / `extra_body` | 可调默认；均可空；`extra_body` 须为 JSON 对象 |

**`model_service_profile`**

| 列 | 说明 |
|---|---|
| `max_tokens` / `context_window` / `extra_body` | 可调默认（覆盖目录同名项）；已删除 `temperature`、`top_p`、`timeout_ms` |

私有模型：4 个固定能力经配置表单写入私有目录；3 个可调默认只写在配置上，私有目录这 3 列留空。

## 默认值合并

端点查询合并配置与目录的可调默认：

- `contextWindow`、`maxTokens`：配置有值用配置，否则用目录，否则为空
- `extraBody`：先放目录再放配置，同名顶层 key 配置覆盖

## 能力接口

`GET /model_service_profile/capabilities`：当前机构配置与目录均 `ACTIVE` 的 LLM，返回 `modelName`、`defaultFlag`、四项固定能力，以及合并后的 `contextWindow`、`maxTokens`。
