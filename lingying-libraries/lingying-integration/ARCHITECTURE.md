# lingying-integration 架构说明

第三方能力集成模块，对外提供**厂商无关**的门面与 DTO，内部按 SPI 注册多厂商实现。

## 包结构

| 包 | 职责 |
|----|------|
| `integration.config` | Spring Boot 自动装配、组件扫描 |
| `integration.digitalhuman.facade` | 数字人统一门面（业务层入口） |
| `integration.digitalhuman.spi` | 数字人厂商 SPI 契约 |
| `integration.digitalhuman.dto` | 中立命令/结果 DTO |
| `integration.digitalhuman.config` | 路由配置与 Provider 注册表 |
| `integration.digitalhuman.duix` | Duix 适配器与 DTO 映射 |
| `integration.duix` | Duix HTTP SDK（仅适配层依赖） |
| `integration.ai.facade` | AI 生成统一门面 |
| `integration.ai.spi` | 对话 / 文生图 / 图生视频 SPI |
| `integration.ai.volc` | 火山方舟（volc-ark）适配器 |
| `integration.volcengine` | 火山引擎底层 HTTP 与配置 |
| `integration.portable` | 便携版 Ark 文生图、真人图生视频 |
| `integration.aliyun` | OSS、实人认证等云服务 |
| `integration.utils` | 集成层工具类 |

## 路由规则

异步任务优先使用**库表**中的厂商编码，其次 MQ 载荷，最后 `application.yml` 默认值：

- 数字人：`dh_provider_code` → `integration.digital-human.provider`（默认 `duix`）
- AI：`ai_provider_code` / `provider_code` → `integration.ai.provider`（默认 `volc-ark`）

注册表在找不到指定编码时会记录警告并回退到已加载的第一个实现。

## 音频与口播

口播/音频合成统一使用 **参考音频 URL**（`referenceAudioUrl` / `audioUrl`），对应业务表 `result_audio_url`，不再依赖 Duix `voice_id` 作为调用入参。`legacyVoiceId` 仅作可选落库字段。

## 图生数字人景别（跟随参考图）

文字生/图生数字人提交 Seedance 时，请求体含 `reference_image`；提示词由 `DoubaoProperties.resolveTextDhVideoPrompt(..., referenceImageUrl)` 拼装：

- 有参考图 URL：固定要求成片构图、取景与**参考图完全一致**（不写死半身/全身，由 Seedance 读图）
- `videoPrompt`：**优先**作为用户画面/表演主描述；完整质量基线（口播风格、镜头、画质、强制约束、无字幕、跟图一致等）自动拼接在其后
- 未传 `videoPrompt`：仅使用 `integration.doubao.text-dh-video-prompt` 或内置完整质量基线模板

`ReferenceImageFramingDetector` 保留为可选工具类，**不参与**默认拼词路径。

## 业务层调用约定

- 数字人：`DigitalHumanIntegrationFacade`
- AI：`AiIntegrationFacade`
- 不要直接注入 `DuixAvatarSdk` 或 `VolcArkService`（除集成层内部与回调解析）
