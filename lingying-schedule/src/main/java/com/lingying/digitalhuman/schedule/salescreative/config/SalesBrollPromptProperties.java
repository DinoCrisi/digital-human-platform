package com.lingying.digitalhuman.schedule.salescreative.config;

import cn.hutool.core.util.StrUtil;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 空镜 videoPrompt 生成策略（结构化 v2 / 质量日志 / 负向词表）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "sales.broll.prompt")
public class SalesBrollPromptProperties {

    /**
     * structured-v2：SalesBrollVideoPromptSpec shotBrief + 视频高阶语序（默认）；
     * legacy：仅单段 videoPrompt，不做 shotBrief 重组（灰度回退）。
     */
    private String profile = "structured-v2";

    /** 弱 prompt 或兜底模板时打 WARN，便于积累负样本 */
    private boolean logWeakPrompts = true;

    /** videoPrompt 英文词数上限 */
    private int maxWords = 120;

    /** P2：弱 visualIntent 是否启用 LLM 微调（阶段 1.5） */
    private boolean visualIntentLlmRefineEnabled = true;

    /** 额外禁止出现在 videoPrompt 中的短语（小写匹配） */
    private List<String> blockedPhrases = new ArrayList<>();

    public boolean isStructuredV2() {
        return !"legacy".equalsIgnoreCase(StrUtil.blankToDefault(profile, "structured-v2"));
    }
}
