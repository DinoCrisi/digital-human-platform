/**
 * 火山引擎（豆包/方舟）集成：
 * <ul>
 *   <li>{@code config} — Spring 配置与 {@code integration.doubao} 属性</li>
 *   <li>{@code portable} — HTTP Bearer 文生图 / Seedance 图生视频（无 SDK 依赖）</li>
 *   <li>{@code mapper} — 方舟 API 响应 → {@link com.lingying.digitalhuman.integration.ai.dto} 中立 DTO</li>
 *   <li>{@code enums} — 方舟专有枚举（如任务状态 raw 值）</li>
 *   <li>{@code dto} — 仅方舟内部使用的 DTO</li>
 * </ul>
 * 业务层请通过 {@link com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade} 访问 AI 能力。
 */
package com.lingying.digitalhuman.integration.volcengine;
