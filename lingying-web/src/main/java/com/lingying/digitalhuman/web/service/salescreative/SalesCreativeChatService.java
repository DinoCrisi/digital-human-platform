package com.lingying.digitalhuman.web.service.salescreative;



import cn.hutool.core.util.StrUtil;

import com.alibaba.fastjson.JSON;

import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeChatRequest;

import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeMessageVo;

import com.lingying.digitalhuman.core.entity.SalesCreativeSession;

import com.lingying.digitalhuman.core.entity.SalesScriptItem;

import com.lingying.digitalhuman.core.message.GlobalSseMessage;

import com.lingying.digitalhuman.core.message.SalesCreativeChatSseMsg;

import com.lingying.digitalhuman.web.service.LlmScriptService;

import io.reactivex.disposables.Disposable;

import jakarta.annotation.Resource;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;



import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.UUID;

import java.util.regex.Pattern;



@Slf4j

@Service

public class SalesCreativeChatService {



    private static final Pattern CONSULT_OVERRIDE_PATTERN = Pattern.compile(
            "(取|起|想|换).{0,10}(名|名字|标题|题目)|"
                    + "命名|叫什么|标题建议|换个标题|取个标题|"
                    + "解释|说明|分析一下|分析下|评价|点评|好不好|怎么样|可以吗|合规|什么意思|是什么意思|"
                    + "缩短|精简|扩写|润色|优化一下|"
                    + "有没有问题|是否合适|给点建议|建议一下");

    /** 指代会话中已有内容（非明确要求新写一条） */
    private static final Pattern REFERENCE_EXISTING_PATTERN = Pattern.compile(
            "(刚才|刚刚|上面|这条|这篇|这一篇|上一段|之前(生成|写)?的|刚才那|刚刚那|上面那)");

    /**
     * 明确要求新写口播/脚本。
     * 优先：以「帮我写/帮我生成」开头且句中含 文案/脚本/口播；「生成…文案」中间允许较长描述（最多 100 字）。
     * consult 优先规则仍在本模式之前判定，避免「取名字、合规吗」等误入 generate。
     */
    private static final Pattern STRONG_GENERATE_PATTERN = Pattern.compile(
            "^帮我(写|生成).*(文案|脚本|口播)|"
                    + "(写|生成|创作|撰写|编写).{0,100}(一)?(条|篇|个)?(口播)?(文案|脚本)|"
                    + "(写|生成|创作|撰写|编写).{0,100}口播文案|"
                    + "来一(条|篇).{0,100}(文案|脚本|口播)?|"
                    + "推荐一(条|篇)|"
                    + "重新(写|生成)一(条|篇)?(文案|脚本|口播)?");

    private static final Pattern EXPLICIT_NEW_GENERATE_PATTERN = Pattern.compile(
            "(新的|另一条|再来一(条|篇)|再写一(条|篇)|重新来一(条|篇))");


    @Resource

    private SalesCreativePersistenceService persistenceService;

    @Resource

    private LlmScriptService llmScriptService;



    @Transactional(rollbackFor = Exception.class)

    public Map<String, Object> chat(Long userId, SalesCreativeChatRequest request) {

        ChatContext ctx = prepareChat(userId, request);

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("sessionId", String.valueOf(ctx.session().getId()));

        result.put("intent", ctx.intent());



        switch (ctx.intent()) {

            case "modify" -> handleModify(ctx.session(), request, ctx.params(), result, ctx.modifyContext());

            case "generate" -> handleGenerate(ctx.session(), request.getMessage(), result);

            default -> handleConsult(ctx.session(), request.getMessage(), result);

        }



        result.put("messages", persistenceService.loadHotMessages(ctx.session().getId()));

        return result;

    }



    public Flux<String> streamChat(Long userId, SalesCreativeChatRequest request) {

        ChatContext ctx = prepareChat(userId, request);

        String taskId = UUID.randomUUID().toString().replace("-", "");

        String sessionId = String.valueOf(ctx.session().getId());

        String intent = ctx.intent();



        StreamPlan plan = buildStreamPlan(ctx, request);

        if (plan == null) {

            return Flux.just(JSON.toJSONString(GlobalSseMessage.fail(

                    taskId,

                    SalesCreativeChatSseMsg.error("无法处理当前聊天请求"))));

        }



        return Flux.create(sink -> {

            sink.next(JSON.toJSONString(GlobalSseMessage.success(

                    taskId,

                    SalesCreativeChatSseMsg.meta(sessionId, intent))));



            StringBuilder buffer = new StringBuilder();

            Disposable disposable = llmScriptService.streamChatCompletions(

                            plan.messages(),

                            plan.temperature(),

                            plan.maxTokens(),

                            plan.logLabel())

                    .subscribe(

                            delta -> {

                                buffer.append(delta);

                                sink.next(JSON.toJSONString(GlobalSseMessage.success(

                                        taskId,

                                        SalesCreativeChatSseMsg.delta(delta))));

                            },

                            error -> {

                                log.error("销售创作台流式聊天异常 sessionId={}", sessionId, error);

                                sink.next(JSON.toJSONString(GlobalSseMessage.fail(

                                        taskId,

                                        SalesCreativeChatSseMsg.error(

                                                StrUtil.blankToDefault(error.getMessage(), "AI 服务暂时不可用")))));

                                sink.complete();

                            },

                            () -> {
                                Long sid = ctx.session().getId();
                                Long uid = ctx.session().getUserId();
                                Long parentScriptItemId = ctx.modifyContext().parent() != null
                                        ? ctx.modifyContext().parent().getId()
                                        : null;
                                String parentTitle = ctx.modifyContext().title();
                                String aiContent = buffer.toString();

                                Mono.fromCallable(() -> persistenceService.persistStreamChatReply(
                                                sid,
                                                uid,
                                                intent,
                                                request.getMessage(),
                                                parentScriptItemId,
                                                parentTitle,
                                                ctx.params(),
                                                aiContent))
                                        .subscribeOn(Schedulers.boundedElastic())
                                        .subscribe(
                                                payload -> {
                                                    try {
                                                        sink.next(JSON.toJSONString(GlobalSseMessage.success(
                                                                taskId,
                                                                SalesCreativeChatSseMsg.complete(
                                                                        sessionId,
                                                                        payload.intent(),
                                                                        payload.messages(),
                                                                        payload.reply(),
                                                                        payload.modifiedScript()))));
                                                    } catch (Exception ex) {
                                                        log.error("销售创作台流式聊天 SSE 序列化失败 sessionId={}", sessionId, ex);
                                                        sink.next(JSON.toJSONString(GlobalSseMessage.fail(
                                                                taskId,
                                                                SalesCreativeChatSseMsg.error("推送聊天结果失败，请稍后重试"))));
                                                    }
                                                    sink.complete();
                                                },
                                                error -> {
                                                    log.error("销售创作台流式聊天落库失败 sessionId={}", sessionId, error);
                                                    String reason = StrUtil.blankToDefault(
                                                            error.getMessage(),
                                                            "保存聊天结果失败，请稍后重试");
                                                    sink.next(JSON.toJSONString(GlobalSseMessage.fail(
                                                            taskId,
                                                            SalesCreativeChatSseMsg.error(reason))));
                                                    sink.complete();
                                                });
                            });



            sink.onCancel(() -> {

                log.warn("前端断开销售创作台流式聊天 sessionId={}", sessionId);

                if (!disposable.isDisposed()) {

                    disposable.dispose();

                }

            });

        });

    }



    private ChatContext prepareChat(Long userId, SalesCreativeChatRequest request) {

        SalesCreativeSession session = resolveSession(userId, request.getSessionId());

        String message = request.getMessage().trim();

        persistenceService.saveUserChatMessage(session, message);

        Map<String, String> params = persistenceService.parseSessionParams(session);

        String intent = resolveIntent(request, message, session);
        ModifyContext modifyContext = resolveModifyContext(session, request, intent);

        if ("modify".equals(intent) && !modifyContext.valid()) {

            intent = "consult";

        }

        return new ChatContext(session, params, intent, modifyContext);

    }



    private StreamPlan buildStreamPlan(ChatContext ctx, SalesCreativeChatRequest request) {

        return switch (ctx.intent()) {

            case "modify" -> new StreamPlan(

                    llmScriptService.buildModifyMessages(

                            ctx.modifyContext().originalContent(),

                            request.getMessage()),

                    0.7,

                    2500,

                    "引用改稿");

            case "generate" -> new StreamPlan(

                    llmScriptService.buildGenerateStreamMessages(request.getMessage()),

                    0.85,

                    2500,

                    "单条生成");

            default -> {

                List<Map<String, String>> history = persistenceService.loadChatHistoryForLlm(ctx.session().getId(), 16);

                if (!history.isEmpty()) {

                    history.remove(history.size() - 1);

                }

                yield new StreamPlan(

                        llmScriptService.buildConsultMessages(history, request.getMessage()),

                        0.7,

                        2000,

                        "销售咨询");

            }

        };

    }



    private void handleConsult(SalesCreativeSession session, String message, Map<String, Object> result) {
        List<Map<String, String>> history = persistenceService.loadChatHistoryForLlm(session.getId(), 16);
        if (!history.isEmpty()) {
            history.remove(history.size() - 1);
        }
        String reply = llmScriptService.chatConsult(history, message);
        SalesCreativeMessageVo vo = persistenceService.saveAssistantText(session, reply, "consult");
        result.put("reply", vo);
    }



    private void handleGenerate(SalesCreativeSession session, String message, Map<String, Object> result) {
        Map<String, Object> generated = llmScriptService.chatGenerateOne(message);
        String title = String.valueOf(generated.getOrDefault("title", "AI 生成文案"));
        String content = String.valueOf(generated.getOrDefault("content", ""));
        SalesCreativeMessageVo vo = persistenceService.saveInlineScript(
                session,
                title,
                content,
                "已根据您的要求生成一条口播文案：",
                null);
        result.put("reply", vo);
    }



    private void handleModify(

            SalesCreativeSession session,

            SalesCreativeChatRequest request,

            Map<String, String> params,

            Map<String, Object> result,

            ModifyContext modifyContext) {



        if (!modifyContext.valid()) {

            handleConsult(session, request.getMessage(), result);

            result.put("intent", "consult");

            return;

        }



        String modified = llmScriptService.modifyScript(modifyContext.originalContent(), request.getMessage());

        String explanation = String.format("已根据您的要求\"%s\"对脚本进行了调整。", request.getMessage());

        SalesCreativeMessageVo vo = persistenceService.saveModifiedScript(

                session, modifyContext.parent(), modifyContext.title(), modified, explanation, "modify");

        result.put("reply", vo);

        result.put("modifiedScript", modified);

    }



    private ModifyContext resolveModifyContext(

            SalesCreativeSession session,

            SalesCreativeChatRequest request,

            String intent) {



        if (!"modify".equals(intent)) {

            return ModifyContext.invalid();

        }



        SalesCreativeChatRequest.QuotedScript quoted = request.getQuotedScript();

        SalesScriptItem parent = null;

        String originalContent = null;

        String title = null;



        if (quoted != null && StrUtil.isNotBlank(quoted.getId())) {

            try {

                parent = persistenceService.getScriptItem(Long.valueOf(quoted.getId()), session.getUserId());

            } catch (NumberFormatException ignored) {

                // fall through

            }

        }

        if (parent != null) {

            originalContent = parent.getContent();

            title = parent.getTitle();

        } else if (quoted != null && StrUtil.isNotBlank(quoted.getContent())) {

            originalContent = quoted.getContent();

            title = StrUtil.blankToDefault(quoted.getTitle(), "修改后的文案");

        }

        if (StrUtil.isBlank(originalContent)) {

            return ModifyContext.invalid();

        }

        return new ModifyContext(parent, title, originalContent);

    }



    private SalesCreativeSession resolveSession(Long userId, String sessionId) {

        if (StrUtil.isNotBlank(sessionId)) {

            return persistenceService.requireHotSession(Long.valueOf(sessionId), userId);

        }

        return persistenceService.getOrCreateTodaySession(userId);

    }



    private String resolveIntent(SalesCreativeChatRequest request, String message, SalesCreativeSession session) {

        SalesCreativeChatRequest.QuotedScript quoted = request.getQuotedScript();

        if (quoted != null && (StrUtil.isNotBlank(quoted.getContent()) || StrUtil.isNotBlank(quoted.getId()))) {

            return "modify";

        }

        if (matchesConsultOverride(message)) {

            return "consult";

        }

        boolean referencesExisting = matchesReferenceExisting(message);

        boolean recentChatScript = hasRecentAssistantScriptInChat(session.getId());

        if (matchesStrongGenerate(message)) {

            if (referencesExisting && recentChatScript && !matchesExplicitNewGenerate(message)) {

                return "consult";

            }

            return "generate";

        }

        if (referencesExisting && recentChatScript) {

            return "consult";

        }

        return "consult";

    }

    private static boolean matchesConsultOverride(String message) {

        return StrUtil.isNotBlank(message) && CONSULT_OVERRIDE_PATTERN.matcher(message).find();

    }

    private static boolean matchesReferenceExisting(String message) {

        return StrUtil.isNotBlank(message) && REFERENCE_EXISTING_PATTERN.matcher(message).find();

    }

    private static boolean matchesStrongGenerate(String message) {

        return StrUtil.isNotBlank(message) && STRONG_GENERATE_PATTERN.matcher(message).find();

    }

    private static boolean matchesExplicitNewGenerate(String message) {

        return StrUtil.isNotBlank(message) && EXPLICIT_NEW_GENERATE_PATTERN.matcher(message).find();

    }

    /**
     * 最近 chat 区是否刚出现过 assistant 文案卡片（单条生成 / 改稿结果）。
     */
    private boolean hasRecentAssistantScriptInChat(Long sessionId) {

        List<SalesCreativeMessageVo> messages = persistenceService.loadHotMessages(sessionId);

        int chatTurns = 0;

        for (int i = messages.size() - 1; i >= 0; i--) {

            SalesCreativeMessageVo msg = messages.get(i);

            if (!SalesCreativePersistenceService.SECTION_CHAT.equals(msg.getSection())) {

                continue;

            }

            chatTurns++;

            if (chatTurns > 12) {

                break;

            }

            if ("assistant".equals(msg.getRole()) && isChatScriptCardKind(msg.getKind())) {

                return true;

            }

        }

        return false;

    }

    private static boolean isChatScriptCardKind(String kind) {

        return "script-inline".equals(kind) || "modified".equals(kind);

    }



    private record ChatContext(

            SalesCreativeSession session,

            Map<String, String> params,

            String intent,

            ModifyContext modifyContext) {

    }



    private record ModifyContext(SalesScriptItem parent, String title, String originalContent) {

        static ModifyContext invalid() {

            return new ModifyContext(null, null, null);

        }



        boolean valid() {

            return StrUtil.isNotBlank(originalContent);

        }

    }



    private record StreamPlan(

            List<Map<String, Object>> messages,

            double temperature,

            int maxTokens,

            String logLabel) {

    }



}

