package com.lingying.digitalhuman.web.utils;

import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.constants.CopywritingConstants;
import com.lingying.digitalhuman.common.enums.CopywritingTypeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.dto.AICopywritingCreationDto;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AI 文案创作：提示词组装与结果拆分。
 */
public final class CopywritingUtils {

    private CopywritingUtils() {
    }

    public static CopywritingTypeEnum validateAndResolveType(AICopywritingCreationDto info) {
        CopywritingTypeEnum type;
        try {
            type = CopywritingTypeEnum.fromCode(info.getType());
        } catch (IllegalArgumentException e) {
            throw BusinessException.error(e.getMessage());
        }
        if (type == CopywritingTypeEnum.VIRAL_IMITATION) {
            if (info.getToneStyle() == null) {
                throw BusinessException.error("爆款文案仿写须选择语气风格");
            }
            if (StrUtil.isBlank(info.getOriginTxt())) {
                throw BusinessException.error("爆款文案仿写须提供参考文案");
            }
        }
        return type;
    }

    public static String resolveSystemPrompt(DoubaoProperties properties, int count, CopywritingTypeEnum type) {
        String template = type == CopywritingTypeEnum.VIRAL_IMITATION
                ? properties.getCopywritingImitationSystemPrompt()
                : properties.getCopywritingSystemPrompt();
        String separator = CopywritingConstants.OPTION_SEPARATOR.trim();
        if (StrUtil.isBlank(template)) {
            template = "你是一个专业的短视频文案专家，请根据用户的需求生成 {count} 条高质量文案。";
        }
        return template
                .replace("{count}", String.valueOf(count))
                .replace("{count_minus_one}", String.valueOf(Math.max(count - 1, 0)))
                .replace("{separator}", separator);
    }

    public static String buildUserPrompt(CopywritingTypeEnum type,
                                         String industryPrompt,
                                         String scenePrompt,
                                         String videoIdea,
                                         String toneStylePrompt,
                                         String originTxt,
                                         int count) {
        String separator = CopywritingConstants.OPTION_SEPARATOR.trim();
        String formatRules = """
                
                【格式严格要求】
                1. 多条文案之间必须严格使用“%s”作为分隔符。
                2. 除分隔符外，每条文案直接输出正文，绝对不要输出任何额外的序号（如 1. 2. 3.）、标题、前缀或总结废话。
                3. 确保最终返回的数据能直接按分隔符拆分为 %d 条独立文案。""".formatted(separator, count);

        if (type == CopywritingTypeEnum.VIRAL_IMITATION) {
            return """
                    【参考爆款文案】（作为结构与表达风格的样例，请学习其钩子、节奏与转化逻辑，禁止照抄原文）
                    %s

                    【行业背景】
                    %s

                    【视频场景】
                    %s

                    【语气风格】
                    %s

                    【改编想法】
                    %s

                    请基于参考文案进行仿写，创作 %d 条符合上述要求的新口播文案。%s""".formatted(
                    originTxt.trim(),
                    blankToDash(industryPrompt),
                    blankToDash(scenePrompt),
                    blankToDash(toneStylePrompt),
                    videoIdea.trim(),
                    count,
                    formatRules);
        }

        return """
                【行业背景】
                %s

                【视频场景】
                %s

                【视频想法】
                %s

                请按要求创作 %d 条风格或侧重点不同的口播文案。%s""".formatted(
                blankToDash(industryPrompt),
                blankToDash(scenePrompt),
                videoIdea.trim(),
                count,
                formatRules);
    }

    public static List<String> splitCopywritings(String fullText) {
        if (StrUtil.isBlank(fullText)) {
            return List.of();
        }

        // 如果后端定义的分隔符是类似 "===" 或 "###"，需要使用 Pattern.quote 转义，防止正则冲突
        String separator = Pattern.quote(CopywritingConstants.OPTION_SEPARATOR.trim());
        String[] parts = fullText.split(separator);

        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            // 额外做一个容错：把 AI 可能不听话加上去的序号或前后不可见字符去掉
            trimmed = StrUtil.removePrefixIgnoreCase(trimmed, "文案：");
            trimmed = StrUtil.removePrefixIgnoreCase(trimmed, "文案:");
            if (StrUtil.isNotBlank(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private static String blankToDash(String value) {
        return StrUtil.isBlank(value) ? "（未指定）" : value.trim();
    }
}