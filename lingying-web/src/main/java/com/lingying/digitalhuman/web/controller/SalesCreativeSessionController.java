package com.lingying.digitalhuman.web.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeChatRequest;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeDayHistoryVo;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeSessionViewVo;
import com.lingying.digitalhuman.core.entity.SalesCreativeSession;
import com.lingying.digitalhuman.web.service.salescreative.SalesCreativeChatService;
import com.lingying.digitalhuman.web.service.salescreative.SalesCreativePersistenceService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;

@Tag(name = "销售创作台会话", description = "文案智囊持久化与会话聊天")
@Validated
@RestController
@RequestMapping("/web/sales/creative/session")
public class SalesCreativeSessionController {

    @Resource
    private SalesCreativePersistenceService persistenceService;
    @Resource
    private SalesCreativeChatService chatService;

    @Operation(summary = "获取当前会话", description = "加载今日热会话或指定会话；已归档会话只读自 OSS")
    @GetMapping("current")
    public R<SalesCreativeSessionViewVo> current(@RequestParam(required = false) Long sessionId) {
        StpUtil.checkLogin();
        return R.ok(persistenceService.loadSessionView(SecurityUtils.getUserId(), sessionId));
    }

    @Operation(summary = "加载上一天记录", description = "返回 beforeDate 之前最近一个有内容的会话；含推荐文案与聊天")
    @GetMapping("previous-day")
    public R<SalesCreativeDayHistoryVo> previousDay(@RequestParam String beforeDate) {
        StpUtil.checkLogin();
        LocalDate date;
        try {
            date = LocalDate.parse(beforeDate);
        } catch (DateTimeParseException e) {
            throw BusinessException.error("beforeDate 格式应为 yyyy-MM-dd");
        }
        SalesCreativeDayHistoryVo vo = persistenceService.loadPreviousDayHistory(SecurityUtils.getUserId(), date);
        if (vo == null) {
            return R.ok(null);
        }
        return R.ok(vo);
    }

    @Operation(summary = "会话聊天", description = "方案 C 混合聊天：咨询 / 单条生成 / 引用改稿（同步，兼容保留）")
    @PostMapping("chat")
    public R<Map<String, Object>> chat(@RequestBody @Valid SalesCreativeChatRequest request) {
        StpUtil.checkLogin();
        return R.ok(chatService.chat(SecurityUtils.getUserId(), request));
    }

    @Operation(summary = "会话聊天（SSE 流式）", description = "流式返回 AI 回复；完成后推送完整 messages")
    @PostMapping(value = "chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@RequestBody @Valid SalesCreativeChatRequest request) {
        StpUtil.checkLogin();
        return chatService.streamChat(SecurityUtils.getUserId(), request);
    }
}
