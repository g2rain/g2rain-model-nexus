# 配置说明

入口为 `g2rain-model-nexus-startup/src/main/resources/application.yml`。

| 配置 | 说明 |
| --- | --- |
| `SERVER_PORT` | HTTP 端口，默认 `8080`。 |
| `SPRING_PROFILES_ACTIVE` | 默认 `nacos`；本地可选 `dev`。 |
| `NACOS_SERVER_ADDR` | Nacos 注册与配置中心地址。 |
| `g2rain.model-nexus.protocol-error-path-patterns` | 使用 OpenAI 协议错误映射的路径，当前含 `/v1/**`。 |

模型供应商 URL、密钥和接入参数由受控配置提供，禁止进入仓库或文档。

## 百度千帆图片 / 视频（协议 `QIANFAN`）

模型目录中协议选 `QIANFAN`，服务地址填千帆推理服务的根地址（末尾带不带 `/v2` 均可），密钥为千帆 API Key。模型类型与模型名：

| 类型 | 模型名 | 说明 |
| --- | --- | --- |
| `IMAGE` | `ernie-image-turbo` | 文生图 |
| `IMAGE` | `musesteamer-air-image` | 文生图 |
| `IMAGE` | `qwen-image`、`flux.1-schnell` 等通用图像生成模型 | 文生图 |
| `IMAGE` | `qwen-image-edit`、`ernie-irag-edit` | 图片编辑，必须带参考图 |
| `VIDEO` | `qianfan-video-v4` | 文生视频、图生视频；缺省 `768P`、5 秒、16:9 |
| `VIDEO` | `musesteamer-*` | 图生视频，必须带参考图 |
| `VIDEO` | `ernie-wizshot-r1` | 参考图生视频，必须带参考图；5–15 秒，缺省 9:16 |
| `VIDEO` | `ernie-wizshot-me-2.0` | 分镜图生视频，必须带参考图 |

## 百度千帆语音识别（协议 `QIANFAN`，类型 `ASR`）

接口为 `POST /v1/audio/transcriptions`（multipart：`file` 必填，`model` 可选，缺省用默认 ASR 配置），上游是千帆“音频文件转写极速版”，同步返回文本。

- 服务地址填 `https://aip.baidubce.com`，与图片 / 视频的千帆推理服务地址不同，须单独建一条模型目录；模型名填 `qianfan-asr-v1`，不是控制台里 `am-` 开头的编号。
- 音频须为 16 kHz，支持 PCM、WAV、MP3、M4A 等格式。
- 缺省开启文本顺滑 `smooth_text=1`（标点、数字格式、口语过滤），可用附加参数 `{"smooth_text": 0}` 关闭，也可传 `filter_sensitive` 等可选参数。
- 超时由 `g2rain.model-nexus.upstream.transcription-timeout` 控制，默认 `60s`。
- 按时长计费、不返回 token，暂不写入用量记录；录音与识别文本不写日志。

## 附加参数

附加参数（`extraBody`）并入请求体，只补请求没有给出的字段，如 `{"resolution": "2K"}`、`{"watermark": true}`。千帆视频按时长计费、不返回 token，视频用量暂不写入用量记录。
