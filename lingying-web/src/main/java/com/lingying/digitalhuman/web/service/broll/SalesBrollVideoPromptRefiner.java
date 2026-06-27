package com.lingying.digitalhuman.web.service.broll;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 空镜 Seedance videoPrompt 质量检测、模板补全与硬约束润色。
 */
public final class SalesBrollVideoPromptRefiner {

    private static final Pattern VAGUE_PHRASE = Pattern.compile(
            "(?i)(beautiful scene|emotional moment|atmospheric mood|generic b-?roll|illustrating:?\\s*$|"
                    + "cinematic mood|stunning scenery|heartwarming moment|inspiring scene|b-roll showing nothing specific)");

    private static final String PROMPT_PREFIX =
            "Cinematic vertical 9:16 documentary b-roll, ";

    private static final String PROMPT_SUFFIX =
            ", warm natural light, shallow depth of field, slow subtle camera movement, "
                    + "realistic texture, documentary realism";

    private SalesBrollVideoPromptRefiner() {
    }

    /** 提示词是否过于空泛，需走 LLM 精修或模板重建 */
    public static boolean isWeakPrompt(String prompt, String scriptAnchor, String visualIntent) {
        if (StrUtil.isBlank(prompt)) {
            return true;
        }
        String p = prompt.trim();
        if (p.length() < 95) {
            return true;
        }
        if (VAGUE_PHRASE.matcher(p).find()) {
            return true;
        }
        String lower = p.toLowerCase(Locale.ROOT);
        int concreteHits = 0;
        for (String token : extractConcreteTokens(scriptAnchor, visualIntent)) {
            if (lower.contains(token.toLowerCase(Locale.ROOT))) {
                concreteHits++;
            }
        }
        if (!extractConcreteTokens(scriptAnchor, visualIntent).isEmpty() && concreteHits == 0) {
            return true;
        }
        long actionWords = Pattern.compile(
                "(?i)\\b(holding|placing|opening|closing|walking|typing|transferring|stacking|"
                        + "staring|gathering|locking|signing|counting|reading|writing|pouring|"
                        + "pushing|pulling|turning|flipping|tapping|scrolling)\\b")
                .matcher(p).results().count();
        return actionWords < 1;
    }

    /** LLM 不可用或精修失败时，由 anchor + visualIntent 拼出可拍摄画面描述 */
    public static String buildFromAnchorAndIntent(String scriptAnchor, String visualIntent) {
        String scene = StrUtil.blankToDefault(visualIntent, scriptAnchor);
        if (StrUtil.isBlank(scene)) {
            return "";
        }
        scene = scene.replaceAll("[\"“”'']", "").trim();
        if (scene.length() > 120) {
            scene = scene.substring(0, 120);
        }
        StringBuilder sb = new StringBuilder(PROMPT_PREFIX);
        sb.append("scene directly visualizing the voiceover line: ");
        sb.append(scene);
        if (StrUtil.isNotBlank(scriptAnchor) && !scene.equals(scriptAnchor.trim())) {
            sb.append(" (voiceover mentions: ");
            String anchorShort = scriptAnchor.trim();
            if (anchorShort.length() > 80) {
                anchorShort = anchorShort.substring(0, 80) + "...";
            }
            sb.append(anchorShort);
            sb.append(')');
        }
        sb.append(PROMPT_SUFFIX);
        return polish(sb.toString(), scriptAnchor, visualIntent);
    }

    public static String polish(String prompt, String scriptAnchor, String visualIntent) {
        if (StrUtil.isBlank(prompt)) {
            return buildFromAnchorAndIntent(scriptAnchor, visualIntent);
        }
        String p = prompt.trim();
        if (!p.toLowerCase(Locale.ROOT).startsWith("cinematic")) {
            p = PROMPT_PREFIX + p;
        }
        String lower = p.toLowerCase(Locale.ROOT);
        if (!lower.contains("9:16") && !lower.contains("vertical")) {
            p = p + ", vertical 9:16";
        }
        if (!lower.contains("documentary")) {
            p = p + ", documentary realism";
        }
        if (!lower.contains("camera") && !lower.contains("push") && !lower.contains("dolly")
                && !lower.contains("pan") && !lower.contains("tracking")) {
            p = p + ", slow subtle camera movement";
        }
        if (!lower.contains("no face") && !lower.contains("no human face")) {
            p = p + ", no human face visible";
        }
        if (!lower.contains("no text") && !lower.contains("no subtitle")) {
            p = p + ", no text, no subtitles, no logos";
        }
        if (!lower.contains("english") && !lower.contains("latin alphabet")) {
            p = p + ", no English text, no English signs or labels, no Latin alphabet";
        }
        if (!anchorMentionsForeign(scriptAnchor)) {
            lower = p.toLowerCase(Locale.ROOT);
            if (!lower.contains("china") && !lower.contains("chinese") && !lower.contains("mainland")) {
                p = p + ", mainland China setting, Chinese domestic environment and props";
            }
            if (!lower.contains("western") && !lower.contains("caucasian") && !lower.contains("european")
                    && !lower.contains("foreigner")) {
                p = p + ", no Western or Caucasian people, no foreigners, East Asian context only";
            }
        }
        return dedupeConstraintClauses(p);
    }

    /** 从 anchor / visualIntent 提取可在英文 prompt 中对齐的关键词（拼音片段、英文词、数字） */
    static List<String> extractConcreteTokens(String scriptAnchor, String visualIntent) {
        Set<String> tokens = new LinkedHashSet<>();
        String combined = (StrUtil.nullToEmpty(scriptAnchor) + " " + StrUtil.nullToEmpty(visualIntent)).trim();
        if (combined.isEmpty()) {
            return List.of();
        }
        for (String en : List.of("phone", "bank", "account", "card", "contract", "insurance", "money",
                "cash", "key", "box", "desk", "table", "window", "rain", "lawyer", "marriage", "family",
                "pawn", "shop", "scroll", "edict", "clan", "deed", "ledger", "bracelet", "ring")) {
            if (combined.contains(en) || combined.contains(mapCnToEnHint(en))) {
                tokens.add(en);
            }
        }
        if (combined.matches(".*\\d+.*")) {
            tokens.add("number");
        }
        return new ArrayList<>(tokens);
    }

    private static String mapCnToEnHint(String en) {
        return switch (en) {
            case "phone" -> "手机";
            case "bank" -> "银行";
            case "account" -> "账户";
            case "card" -> "卡";
            case "contract" -> "合同";
            case "insurance" -> "保险";
            case "money" -> "钱";
            case "cash" -> "现金";
            case "key" -> "钥匙";
            case "box" -> "盒";
            case "desk" -> "桌";
            case "table" -> "桌";
            case "window" -> "窗";
            case "rain" -> "雨";
            case "lawyer" -> "律师";
            case "marriage" -> "婚姻";
            case "family" -> "家族";
            case "pawn" -> "当铺";
            case "shop" -> "铺";
            case "scroll" -> "诏";
            case "edict" -> "旨";
            case "clan" -> "族";
            case "deed" -> "契";
            case "ledger" -> "账";
            case "bracelet" -> "镯";
            case "ring" -> "戒";
            default -> "";
        };
    }

    private static String dedupeConstraintClauses(String prompt) {
        String[] parts = prompt.split(",\\s*");
        Set<String> seen = new LinkedHashSet<>();
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            String key = part.trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || seen.contains(key)) {
                continue;
            }
            seen.add(key);
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(part.trim());
        }
        return out.toString();
    }

    private static boolean anchorMentionsForeign(String anchor) {
        if (StrUtil.isBlank(anchor)) {
            return false;
        }
        String[] cnKeywords = {"外国", "海外", "欧美", "西方", "纽约", "伦敦", "巴黎", "美国", "英国",
                "日本", "韩国", "美元", "欧元", "护照", "签证", "留学", "外企", "外籍"};
        for (String kw : cnKeywords) {
            if (anchor.contains(kw)) {
                return true;
            }
        }
        String lower = anchor.toLowerCase(Locale.ROOT);
        return lower.contains("english") || lower.contains("global") || lower.contains("international")
                || lower.contains("foreign") || lower.contains("abroad") || lower.contains("western");
    }
}
