# 前端 Agent 对接文档：图生数字人“AI优化图片”按钮

## 目标
- 在“上传人物照片”区域增加“AI优化”按钮。
- 用户点击后触发后端异步优化任务，成功后把优化图加入当前图片列表，并允许设为主图。

## 联调前你需要确认（前端侧）
- 后端已提供：
  - `POST /web/assetDigitalHuman/optimizeImage`
  - `POST /common/imageTask`
- 测试账号具备该能力（若后端启用 feature limit / feature flag）
- 上传图片 URL 来自后端允许的 OSS 白名单域名（否则会报参数错误）

## 你需要改的页面模块
- 图生数字人创建页（上传正脸图 + 其他角度图）。
- 如果同一组件复用于文生数字人“上传图确认”，同样接入。

## 后端接口（约定）
### 1) 提交优化任务
- `POST /web/assetDigitalHuman/optimizeImage`
- 请求：
```json
{
  "sourceImgUrl": "https://oss.example.com/dh/raw/a.jpg",
  "optimizePrompt": "提升清晰度，修复模糊，保持五官不变",
  "size": "1024x1536",
  "quality": "high",
  "responseFormat": "b64_json"
}
```
- 响应：
```json
{ "code": 200, "msg": "success", "data": "1950834729384" }
```

失败示例（前端需兜底展示）：
```json
{ "code": 500, "msg": "源图片地址不合法或不可访问", "data": null }
```

### 2) 查询任务状态（复用）
- `POST /common/imageTask`
- 请求：
```json
{ "id": 1950834729384 }
```
- 响应：
```json
{
  "id": 1950834729384,
  "imgUrl": "https://oss.example.com/dh/optimized/xxx.png",
  "status": 1,
  "createdAt": "2026-06-17 17:40:21"
}
```

## 状态机（前端必须实现）
- `idle`：可点击“AI优化”
- `submitting`：提交请求中（按钮禁用）
- `processing`：轮询中（按钮显示“优化中...”）
- `success`：拿到 `imgUrl`，插入列表并提示“优化完成”
- `failed`：提示失败，可重试

轮询策略：
- 间隔：2~3s
- 超时：120s
- 终止条件：
  - `status=1` -> 成功
  - `status=2` -> 失败
  - 超时 -> 失败

建议超时提示：
- `图片优化耗时较长，请稍后在列表中刷新查看`

## UI/交互细节
### 图片卡片动作
- 每张图右上角新增按钮：`AI优化`
- 优化中显示 loading 覆盖层（仅当前图片卡）
- 成功后新增“优化版”角标

### 成功回填
- 把新 `imgUrl` 插入当前列表（紧随原图）
- 默认不强制替换主图；提供“设为主图”按钮
- 若用户删除原图，不应自动删优化图

### 失败回填
- 仅当前图片卡片恢复可点击
- 保留用户原图与当前选择状态
- 不改变 `frontalPhoto/otherPhotos` 已选结果

### 提交 `imgGenDH` 时
- `frontalPhoto`：取当前“主图”
- `otherPhotos`：其余图片（包括优化图）

## 文案建议
- 按钮：`AI优化`
- 处理中：`优化中...`
- 成功：`图片优化完成`
- 失败：`AI优化失败，请重试`
- 超时：`优化超时，请稍后重试`

## 防抖与并发控制
- 同一张图不允许并发触发多个优化任务。
- 页面级最多并发 2 个优化任务（避免频繁调用）。
- 切页/卸载时停止轮询，避免内存泄漏。

## 错误处理
- 400 参数错误：直接 toast 后恢复按钮。
- 401/403：走登录态处理。
- 5xx 或网络异常：toast + 提供重试。
- 若 `status=2` 且返回 `errorMsg`（后端后续支持），优先展示。

## 埋点建议（可选）
- `click_optimize_image`
- `optimize_image_success`
- `optimize_image_failed`
- 字段：`source_type(main/other)`、`latency_ms`、`retry_count`

## 验收清单
- [ ] 能提交优化任务并开始轮询
- [ ] 成功后列表出现优化图
- [ ] 可将优化图设为主图并提交 `imgGenDH`
- [ ] 失败与超时提示可见且可重试
- [ ] 离开页面后无残留轮询

## 给前端 Agent 的实现顺序建议
1. 先补 API client（`optimizeImage` + `imageTask` 复用）
2. 再加状态机与轮询 hook（可复用现有任务轮询器）
3. 最后接入 UI（按钮、loading、成功/失败提示）
4. 联调时优先验证 3 条路径：成功、失败、超时
