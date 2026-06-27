# 前端对接文档：图生数字人「AI 优化图片」

> **文档版本**：2026-06-18（对齐后端 `dev` @ `40b1187`）  
> **后端设计文档**：`2026-06-17-img-optimize-gpt-image2-design.md`  
> **说明**：本文档已按当前 Java 实现校对；若后端再改，以 Controller/DTO/VO 源码为准。

---

## 1. 目标

- 在「图生数字人」上传人物照片区域，为每张已上传图增加 **「AI 优化」** 按钮。
- 点击后提交异步任务，轮询完成后将 **优化图 OSS URL** 加入当前列表，可设为主图。
- 提交 `imgGenDH` 时，优化图与原图 **无区别**，均为公网 HTTPS 图片 URL。

---

## 2. 联调前置条件

| 项 | 要求 |
|----|------|
| 服务 | `lingying-web` + `lingying-schedule` 均已部署且 `integration.gpt-image.enabled=true` |
| 功能限额 | 运维已在临时功能限额系统注册 **`IMG_OPTIMIZE`**（`TmpFeatureCodeEnum.IMG_OPTIMIZE_CODE`），否则提交接口会被限额拦截 |
| 数据库 | 已有环境执行 `docs/sql/2026-06-17_t_asset_img_optimize_columns.sql`；新环境执行 `docs/sql/t_asset_img_create_table.sql` |
| 源图 URL | 必须是 **https**，扩展名 **`.jpg` / `.jpeg` / `.png` / `.webp`**，且为本 OSS bucket 域名（或运维已配置 CDN 到 `allow-source-hosts`） |
| 登录态 | 与现有接口相同，需携带 Sa-Token |

---

## 3. 接口一览

全局前缀：`/lingying`（见 `server.servlet.context-path`）

| 用途 | 方法 | 路径 | 说明 |
|------|------|------|------|
| 提交优化 | POST | `/lingying/web/assetDigitalHuman/optimizeImage` | 返回 `imgTaskId`（字符串） |
| 查询任务 | POST | `/lingying/common/imageTask` | **复用文生图轮询**，与优化共用 |
| 图生数字人 | POST | `/lingying/web/assetDigitalHuman/imgGenDH` | **无改动**，优化图当普通 URL 传入 |

---

## 4. 提交优化任务

### 4.1 请求

`POST /lingying/web/assetDigitalHuman/optimizeImage`

**Headers**：与其它 web 接口一致（登录 token）

**Body**（`OptimizeImageDto`）：

| 字段 | 必填 | 说明 |
|------|------|------|
| `sourceImgUrl` | **是** | 待优化图片 OSS 公网 URL |
| `optimizePrompt` | 否 | 优化提示词，**最长 500 字**；不传则使用服务端默认：<br>「提升清晰度，修复模糊与噪点，保持人脸五官与发型一致，背景简洁干净」 |
| `size` | 否 | 默认 `1024x1536`；合法值：`1024x1024` / `1024x1536` / `1536x1024` / `auto` |
| `quality` | 否 | 默认 `high`；合法值：`low` / `medium` / `high` / `auto` |
| `responseFormat` | 否 | 默认 `b64_json`；合法值：`b64_json` / `url`（前端 **建议不传**，用默认即可） |

**最小请求示例**（推荐）：

```json
{
  "sourceImgUrl": "https://your-bucket.oss-cn-beijing.aliyuncs.com/dh/raw/a.jpg"
}
```

**完整请求示例**：

```json
{
  "sourceImgUrl": "https://your-bucket.oss-cn-beijing.aliyuncs.com/dh/raw/a.jpg",
  "optimizePrompt": "提升清晰度，修复模糊，保持五官不变",
  "size": "1024x1536",
  "quality": "high"
}
```

### 4.2 成功响应

```json
{
  "code": 200,
  "msg": "success",
  "data": "1950834729384"
}
```

- `data` 为 **字符串类型** 的 `imgTaskId`（`t_asset_img.id`），轮询时传给 `imageTask.id`（**Long/Number** 均可，后端 `AssetImgTaskDto.id` 为 Long）。

### 4.3 常见失败 `msg`（直接 toast）

| msg | 原因 |
|-----|------|
| `源图片地址不能为空` | 未传 `sourceImgUrl` |
| `源图片地址不合法或不可访问` | 非 https、非白名单域名、扩展名不对 |
| `仅支持 jpg/png/webp 图片优化` | 源图扩展名不支持 |
| `size 参数不合法` / `quality 参数不合法` / `responseFormat 参数不合法` | 枚举值错误 |
| `优化提示词长度不能超过500` | prompt 过长 |
| `图片优化能力未开启` | 后端 `gpt-image.enabled=false` |
| `图片优化服务未配置，请联系管理员` | 未配 API Key |
| 限额相关文案 | `IMG_OPTIMIZE` 未开通或次数用尽 |

---

## 5. 查询任务状态（轮询）

### 5.1 请求

`POST /lingying/common/imageTask`

```json
{
  "id": 1950834729384
}
```

### 5.2 响应（`AssetImgTaskVo`）

```json
{
  "id": "1950834729384",
  "imgUrl": "https://your-bucket.oss-cn-beijing.aliyuncs.com/lingying/digital-human/optimize-image/1950834729384/xxx.png",
  "status": 1,
  "createdAt": "2026-06-17T17:40:21",
  "errorMsg": null
}
```

| 字段 | 说明 |
|------|------|
| `id` | 任务 ID（JSON 可能序列化为字符串） |
| `status` | `0` 生成中 / `1` 成功 / `2` 失败 |
| `imgUrl` | **仅 `status=1` 时有值**，已是 OSS 公网地址，可直接用于 `imgGenDH` |
| `errorMsg` | **`status=2` 时展示**，如「图片优化服务暂不可用，请稍后重试」「任务投递失败，请重试」 |
| `createdAt` | 创建时间 |

**注意**：

- 响应 **不含 `taskType`**，文生图与图片优化共用同一 VO；前端只需按 `id` 轮询即可。
- 仅能查询 **当前登录用户自己提交的任务**（后端按任务队列记录校验归属）；查他人 ID 会报「图片任务不存在或已删除」。

### 5.3 可选：SSE 推送

与文生图共用 Redis topic **`text_gen_image_result`**（若页面已监听全局 SSE，可复用，字段含 `taskId` / `status` / `imgUrl` / `reason`）。

**图片优化场景仍以 `imageTask` 轮询为主**（实现简单、与文生图兜底一致）。

---

## 6. 前端状态机

```
idle → submitting → processing → success | failed
```

| 状态 | UI |
|------|-----|
| `idle` | 显示「AI优化」，可点击 |
| `submitting` | 按钮 disabled |
| `processing` | 显示「优化中...」，开始轮询 |
| `success` | 取 `imgUrl` 插入列表，toast 成功 |
| `failed` | 展示 `errorMsg` 或通用失败文案，可重试 |

**轮询建议**：

- 间隔：**2~3 秒**
- 超时：**180 秒**（gpt-image 调用 + MQ 消费可能较慢）
- 终止：`status === 1` 成功；`status === 2` 失败；超时提示「优化超时，请稍后重试」

---

## 7. UI / 交互（与后端无关部分，保持原方案）

### 7.1 改动页面

- 图生数字人创建页（正脸 + 其他角度图）。
- 若文生数字人「上传图确认」复用同一组件，同样接入。

### 7.2 成功回填

- 新 `imgUrl` 插入列表（建议紧随原图）。
- 不强制替换主图；提供「设为主图」。
- 优化结果为 **PNG**，默认分辨率 **1024×1536**，满足图生数字人参考图尺寸校验（300–6000px）。

### 7.3 提交 `imgGenDH`

无接口变更：

```json
{
  "name": "我的数字人",
  "videoModelId": 123,
  "frontalPhoto": "https://.../optimized.png",
  "otherPhotos": ["https://.../other.jpg"]
}
```

- `frontalPhoto`：当前主图（可为优化图）。
- `otherPhotos`：其余图片（含优化图、原图）。

---

## 8. 防抖与并发

- 同一张 `sourceImgUrl` 禁止并发多次优化。
- 页面级建议最多 **2 个** 并行优化任务。
- 路由离开 / 组件卸载时 **clearInterval**，停止轮询。

---

## 9. 与旧版文档的差异（重要）

| 旧说明 | 当前实现 |
|--------|----------|
| `optimizePrompt` 必填 | **可选**，不传用服务端默认 prompt |
| `errorMsg` 后续支持 | **已支持**，`status=2` 时返回 |
| 仅写相对路径 | 需加前缀 **`/lingying`** |
| 未提功能限额 | 需开通 **`IMG_OPTIMIZE`** |
| 未提源图限制 | https + jpg/png/webp + OSS 白名单 |

---

## 10. 验收清单

- [ ] 仅传 `sourceImgUrl` 可提交成功
- [ ] 轮询到 `status=1` 后 `imgUrl` 可访问且为 PNG
- [ ] `status=2` 时展示 `errorMsg`
- [ ] 优化图可设为主图并成功提交 `imgGenDH`
- [ ] 非法 URL / 非 OSS 域名提交失败有明确提示
- [ ] 离开页面无残留轮询

---

## 11. 实现顺序建议

1. API Client：`optimizeImage` + 复用 `imageTask`
2. Hook：`useImageOptimizeTask`（submit + poll + 超时）
3. UI：卡片按钮、loading、成功/失败 toast
4. 联调三条路径：**成功**、**失败（故意传非法 URL）**、**超时**

---

## 12. 前端无需改动

- `imgGenDH` / `textGenDH` 接口契约
- 上传 OSS 流程（优化前仍需先上传到 OSS 拿到 URL）
- 文生图 `textGenImage` + `imageTask`（共用表与查询接口，但业务独立）
