# 图生数字人图片优化（gpt-image-2）后端任务文档

## 背景与目标
- 在“图生数字人”上传图片区域新增“AI优化”能力，用户可对已上传图片做增强后再用于 `imgGenDH`。
- 采用异步任务模式，复用现有文生图任务查询方式，减少前后端改造成本。
- 对接 `gpt-image-2` 的 `POST /v1/images/edits`（multipart/form-data）。

## 接入前准备清单（必须先确认）
### 1) 第三方配置（必须）
- `GPT_IMAGE_BASE_URL`：例如 `https://gpt-best.apifox.cn`
- `GPT_IMAGE_API_KEY`：调用三方接口的 Bearer Token
- `GPT_IMAGE_MODEL`：固定 `gpt-image-2`
- 超时配置：连接超时、读超时（建议 5s/60s 起步）

### 2) 环境与网络（必须）
- 服务所在机器可访问三方网关（出网策略、DNS、证书）
- OSS 可写权限正常（优化图最终需转存 OSS）
- 若开启域名白名单，加入三方网关域名

### 3) 安全与合规（必须）
- API Key 只放配置中心/环境变量，不入库、不打日志
- `sourceImgUrl` 只允许 OSS 白名单域名（防 SSRF）
- 限制文件类型（jpg/png/webp）与大小（建议 <= 10MB）

### 4) 数据库与部署（必须）
- 执行 `t_asset_img` 结构迁移（`task_type/source_img_url/error_msg`）
- 先灰度环境验证后再全量
- 增加 feature flag（可快速关闭“AI优化”入口）

### 5) 观测与告警（必须）
- 记录关键日志：`imgTaskId/taskType/httpStatus/latency/failReason`
- 失败率、平均时延、超时率监控
- MQ 积压与消费失败告警

## 设计结论
- 选型：**方案 A（复用 `t_asset_img` + 现有 `imageTask` 查询）**。
- 新增提交接口：`POST /web/assetDigitalHuman/optimizeImage`。
- 查询接口：复用 `POST /common/imageTask`。
- 结果存储：统一转存 OSS，`imageTask.imgUrl` 返回 OSS 地址。

## 范围
### In Scope
- 新增“图片优化任务”提交接口。
- `t_asset_img` 增强最小字段以区分任务类型和记录错误。
- MQ 任务链路支持“文生图/图片优化”分流。
- 调用 gpt-image-2 edits 并将结果回写任务状态。

### Out of Scope
- 前端页面实现细节（单独文档给前端 Agent）。
- 新建独立任务表（本期不做）。
- 复杂多图拼接编辑（本期单图）。

## 现有链路复用点
- `CommonController.imageTask` + `AssetImgServiceImpl.getImageTask` 已可用于轮询状态。
- `AssetImgServiceImpl.submitTextGenImage` 已有：创建 `AssetImg`、预扣次数、事务后投递 MQ。
- `t_asset_img` 状态语义已标准化：`0/1/2`。

## 接口设计
### 1) 提交优化任务
- Path: `POST /web/assetDigitalHuman/optimizeImage`
- Auth: 登录态（与 `imgGenDH` 保持一致）
- Feature Limit: 新增 `IMG_OPTIMIZE_CODE`（建议）

请求体：
```json
{
  "sourceImgUrl": "https://oss.example.com/dh/raw/a.jpg",
  "optimizePrompt": "提升清晰度和肤色自然度，不改变人物身份特征",
  "size": "1024x1536",
  "quality": "high",
  "responseFormat": "b64_json"
}
```

响应：
```json
{
  "code": 200,
  "msg": "success",
  "data": "1950834729384"
}
```

说明：
- `data` 为 `imgTaskId`（复用 `t_asset_img.id`）。
- `size` 默认 `1024x1536`，`quality` 默认 `high`，`responseFormat` 默认 `b64_json`。

### 2) 查询任务（复用）
- Path: `POST /common/imageTask`
- 请求：
```json
{ "id": 1950834729384 }
```
- 响应（现有结构）：
```json
{
  "id": 1950834729384,
  "imgUrl": "https://oss.example.com/dh/optimized/xxx.png",
  "status": 1,
  "createdAt": "2026-06-17 17:40:21"
}
```

## 数据模型变更（最小扩展）
表：`t_asset_img`

新增字段建议：
- `task_type` `varchar(32)`：`TEXT_GEN` / `IMG_OPTIMIZE`
- `source_img_url` `varchar(1024)`：优化任务源图
- `error_msg` `varchar(1024)`：失败原因（可返回前端）
- （可选）`updated_at` 便于排查

兼容原则：
- 老记录 `task_type` 为空时按 `TEXT_GEN` 处理。

## MQ 与任务分流
- 沿用 `MqTopicConstants.TEXT_GEN_IMAGE_TASK`，在 payload 增加 `taskType`。
- 或新增 topic `IMAGE_OPTIMIZE_TASK`（次优，改动更大）。
- 本期推荐：**同 topic + payload 分流**。

建议 payload 增字段：
- `taskType`
- `sourceImgUrl`
- `optimizePrompt`
- `size`
- `quality`
- `responseFormat`

消费侧逻辑：
1. `taskType=TEXT_GEN` -> 原逻辑不变
2. `taskType=IMG_OPTIMIZE` -> 调用 gpt-image-2 edits -> 上传 OSS -> 更新 `t_asset_img`

## gpt-image-2 对接规范
- Endpoint: `/v1/images/edits`
- Header: `Authorization: Bearer <API_KEY>`
- Content-Type: `multipart/form-data`
- 必填：`image`, `prompt`, `model=gpt-image-2`
- 可选：`size`, `quality`, `response_format`

推荐默认值（未传时）：
- `size=1024x1536`
- `quality=high`
- `response_format=b64_json`

响应处理：
- 优先支持 `data[0].b64_json`（默认）
- 兼容 `data[0].url`
- 无论哪种返回，最终统一转成 OSS URL 存 `img_url`

## 安全与校验
- `sourceImgUrl` 必须是白名单 OSS 域名（避免 SSRF）。
- 仅支持图片 MIME（jpg/png/webp）。
- `optimizePrompt` 长度限制（建议 <= 500）。
- `size`、`quality` 枚举校验。
- 失败错误文案统一并脱敏，不透传第三方敏感细节。

## 配置项建议（application-*.yml）
```yaml
integration:
  gpt-image:
    enabled: true
    base-url: https://gpt-best.apifox.cn
    api-key: ${GPT_IMAGE_API_KEY:}
    model: gpt-image-2
    connect-timeout-ms: 5000
    read-timeout-ms: 60000
    default-size: 1024x1536
    default-quality: high
    default-response-format: b64_json
    allow-source-hosts:
      - oss.xxx.com
      - cdn.xxx.com
```

## 联调前置条件（Go/No-Go）
- [ ] 测试环境 API Key 已配置且生效
- [ ] 可从服务机成功 curl 三方 `POST /v1/images/edits`
- [ ] OSS 上传权限验证通过
- [ ] DB 迁移已执行并回归通过
- [ ] 失败重试与超时路径已演练

## 任务拆分（可直接排期）
### T1 接口与 DTO
- 新增 `OptimizeImageDto`
- 新增 `AssetDigitalHumanController.optimizeImage`
- Service 接口：`submitOptimizeImage`

### T2 数据库迁移
- `t_asset_img` 增字段：`task_type/source_img_url/error_msg`
- Mapper/entity 同步

### T3 MQ payload 和 producer
- 扩展 `TextGenImageTaskPayload`（或新 payload）
- `AssetImgServiceImpl` 新增优化任务创建逻辑

### T4 消费端分流
- 文生图消费者增加 `taskType` 分支
- 新增 gpt-image-2 edits 调用器
- 成功/失败状态回写

### T5 三方调用与OSS转存
- 新增 `GptImageEditClient`
- `b64/url` 两种响应处理
- 统一上传 OSS

### T6 监控与告警
- 关键日志：taskId/sourceUrl/thirdPartyLatency/failReason
- 失败计数指标（按 taskType）

### T7 联调与回归
- 与前端联调提交/轮询
- 回归原 `textGenImage` 不受影响

## 测试计划
- 单元测试：参数校验、payload 构建、响应解析
- 集成测试：优化任务从提交到完成全链路
- 回归测试：文生图现有流程、`imageTask` 兼容性
- 异常测试：超时、返回空 data、OSS 上传失败、非法 URL

## 风险与回退
- 风险：第三方超时与费用波动。
- 缓解：异步队列 + 重试上限 + 限流 + 失败可重试。
- 回退：保留文生图旧链路；关闭优化入口 feature flag 即可止损。

## 完成标准（DoD）
- 前端按钮可提交优化并拿到成功图片。
- 任务状态完整可轮询，失败有可读错误。
- 原文生图流程无回归。
- 日志可追踪 `imgTaskId` 全链路。
