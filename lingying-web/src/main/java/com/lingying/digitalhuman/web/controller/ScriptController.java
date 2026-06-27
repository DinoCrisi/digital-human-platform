package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeMessageVo;
import com.lingying.digitalhuman.core.entity.SalesCreativeSession;
import com.lingying.digitalhuman.web.service.LlmScriptService;
import com.lingying.digitalhuman.web.service.ScriptRecommendPromptBuilder;
import com.lingying.digitalhuman.web.service.salescreative.SalesCreativePersistenceService;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import cn.dev33.satoken.stp.StpUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "销售脚本", description = "销售创作台推荐文案与 AI 改稿")
@Validated
@RequestMapping("/web/script")
@RestController
public class ScriptController {

    @Resource
    private LlmScriptService llmScriptService;
    @Resource
    private SalesCreativePersistenceService persistenceService;

    @Operation(summary = "获取今日推荐脚本", description = "需登录；按日随机默认参数生成/读取缓存，返回参数与3条文案")
    @GetMapping("recommend")
    public R<Map<String, Object>> getRecommendScripts() {
        StpUtil.checkLogin();
        Long userId = SecurityUtils.getUserId();
        SalesCreativeSession session = persistenceService.getOrCreateTodaySession(userId);
        List<SalesCreativeMessageVo> existing = persistenceService.loadHotMessages(session.getId());
        if (existing.stream().anyMatch(m -> SalesCreativePersistenceService.SECTION_RECOMMENDATION.equals(m.getSection()))) {
            return R.ok(buildResponseFromPersisted(session, existing, true));
        }
        Map<String, Object> result = llmScriptService.getScriptRecommendation(false, null, null, null);
        enrichAndPersist(session, result, "initial", false);
        return R.ok(result);
    }

    @Operation(summary = "重新生成推荐脚本", description = "需登录；按用户选择的人设/受众/产品强制重新生成")
    @PostMapping("recommend/regenerate")
    public R<Map<String, Object>> regenerateRecommendScripts(@RequestBody @Validated ScriptRecommendRequest request) {
        StpUtil.checkLogin();
        Long userId = SecurityUtils.getUserId();
        SalesCreativeSession session = persistenceService.getOrCreateTodaySession(userId);
        Map<String, Object> result = llmScriptService.getScriptRecommendation(
                true,
                request.getPersona(),
                request.getAudience(),
                request.getProduct()
        );
        enrichAndPersist(session, result, "regenerate", true);
        return R.ok(result);
    }

    @Operation(summary = "修改脚本", description = "需登录；根据修改意见调整口播文案")
    @PostMapping("modify")
    public R<Map<String, String>> modifyScript(@RequestBody @Validated ScriptModifyRequest request) {
        StpUtil.checkLogin();
        String modifiedScript = llmScriptService.modifyScript(
                request.getOriginalContent(),
                request.getModificationRequest()
        );
        String explanation = String.format(
                "已根据您的要求\"%s\"对脚本进行了调整。",
                request.getModificationRequest()
        );
        return R.ok(Map.of(
                "modifiedScript", modifiedScript,
                "explanation", explanation
        ));
    }

    @Operation(summary = "获取知识库信息", description = "查看当前加载的销售知识库")
    @GetMapping("knowledge-base")
    public R<String> getKnowledgeBase() {
        return R.ok(llmScriptService.getKnowledgeBaseInfo());
    }

    private void enrichAndPersist(SalesCreativeSession session, Map<String, Object> result, String source, boolean isRegenerate) {
        persistenceService.persistRecommendBatch(session, result, source, isRegenerate);
        List<SalesCreativeMessageVo> messages = persistenceService.loadHotMessages(session.getId());
        result.put("sessionId", String.valueOf(session.getId()));
        result.put("messages", messages);
        result.put("scripts", persistenceService.extractScriptsFromMessages(messages));
    }

    private Map<String, Object> buildResponseFromPersisted(
            SalesCreativeSession session,
            List<SalesCreativeMessageVo> messages,
            boolean fromCache) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sessionId", String.valueOf(session.getId()));
        response.put("messages", messages);
        response.put("params", persistenceService.parseSessionParams(session));
        response.put("options", ScriptRecommendPromptBuilder.buildOptionsMap());
        response.put("fromCache", fromCache);
        response.put("scripts", persistenceService.extractScriptsFromMessages(messages));
        return response;
    }

    public static class ScriptRecommendRequest {
        @NotBlank(message = "人设不能为空")
        private String persona;

        @NotBlank(message = "受众不能为空")
        private String audience;

        @NotBlank(message = "产品/主题不能为空")
        private String product;

        public String getPersona() {
            return persona;
        }

        public void setPersona(String persona) {
            this.persona = persona;
        }

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public String getProduct() {
            return product;
        }

        public void setProduct(String product) {
            this.product = product;
        }
    }

    public static class ScriptModifyRequest {
        @NotBlank(message = "原始脚本内容不能为空")
        private String originalContent;

        @NotBlank(message = "修改意见不能为空")
        private String modificationRequest;

        public String getOriginalContent() {
            return originalContent;
        }

        public void setOriginalContent(String originalContent) {
            this.originalContent = originalContent;
        }

        public String getModificationRequest() {
            return modificationRequest;
        }

        public void setModificationRequest(String modificationRequest) {
            this.modificationRequest = modificationRequest;
        }
    }
}
