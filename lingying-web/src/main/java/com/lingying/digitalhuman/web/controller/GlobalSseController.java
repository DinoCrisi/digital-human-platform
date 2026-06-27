package com.lingying.digitalhuman.web.controller;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.sse.SseSessionManager;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SSE连接
 *
 * @since: 2026/5/6
 */
@Tag(name = "SSE连接管理", description = "用于管理全局 Server-Sent Events (SSE) 长连接的接口")
//@SaCheckLogin
@Slf4j
@RestController
@RequestMapping("/api/sse")
public class GlobalSseController {

    @Resource
    private SseSessionManager sseSessionManager;

    /**
     * 全局建立连接接口
     * 强烈建议基于当前登录用户的 userId 来建立连接
     */
    @Operation(
            summary = "建立全局 SSE 连接",
            description = "通过指定唯一标识建立客户端与服务端的单向长连接（服务端推送到客户端）。" +
                    "连接建立后会立刻推送一条 `connected` 类型的握手消息。" +
                    "sessionId 规则为 userId|clientId（用于区分同用户多标签页连接）；" +
                    "业务 SSE 推送按 userId 广播至该用户在本节点的全部连接。" +
                    "未传 Client-Id 时回退使用查询参数 id。连接超时 24 小时，并由服务端每 20 秒发送 ping 保活。"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "连接成功建立，返回 text/event-stream 数据流"),
            @ApiResponse(responseCode = "401", description = "当前未登录或 Token 已失效 (受 SaCheckLogin 拦截拦截)")
    })
    @GetMapping(value = "/connect", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter connect(
            @Parameter(description = "客户端标识（未传 Client-Id 头时作为 clientId 使用）", example = "web-tab-1")
            @RequestParam(name = "id") String uid,
            @Parameter(description = "与业务接口一致的客户端 ID，优先于查询参数 id")
            @RequestHeader(value = "Client-Id", required = false) String clientIdHeader) {

        String clientId = StrUtil.isNotBlank(clientIdHeader) ? clientIdHeader.trim() : uid.trim();
        Long userId = SecurityUtils.getUserId();
        String sessionId = SecurityUtils.buildSseSessionId(userId, clientId);

        log.info(">>>> SSE 建连 sessionId={}, clientIdHeaderPresent={}", sessionId, StrUtil.isNotBlank(clientIdHeader));
        return sseSessionManager.connect(String.valueOf(userId), sessionId);
    }
}
