package com.lingying.digitalhuman.web.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 销售创作台文案推荐：三版提示词架构 + 参数选项。
 */
public final class ScriptRecommendPromptBuilder {

    public static final String AUDIENCE_UNLIMITED = "不限";

    public static final List<String> PERSONA_OPTIONS = List.of("理财顾问", "保险规划师", "资深投资者");
    public static final List<String> AUDIENCE_OPTIONS = List.of("中产家庭", "年轻白领", AUDIENCE_UNLIMITED);
    public static final List<String> PRODUCT_OPTIONS = List.of("养老年金", "增额终身寿险", "重疾险");

    private ScriptRecommendPromptBuilder() {
    }

    public static boolean isUnlimitedAudience(String audience) {
        return AUDIENCE_UNLIMITED.equals(audience);
    }

    /** Prompt 中展示的受众语义（「不限」展开为通用受众说明） */
    public static String formatAudienceForPrompt(String audience) {
        if (isUnlimitedAudience(audience)) {
            return "不限（广泛理财/保险关注者，不绑定特定年龄、职业、收入或家庭结构）";
        }
        return audience;
    }

    /** 兜底口播/标题中称呼听众（元数据 audience 字段仍保留「不限」） */
    public static String formatAudienceInCopy(String audience) {
        if (isUnlimitedAudience(audience)) {
            return "很多朋友";
        }
        return audience;
    }

    public static Map<String, List<String>> buildOptionsMap() {
        Map<String, List<String>> options = new LinkedHashMap<>();
        options.put("personas", PERSONA_OPTIONS);
        options.put("audiences", AUDIENCE_OPTIONS);
        options.put("products", PRODUCT_OPTIONS);
        return options;
    }

    public static String buildSystemPrompt() {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是保险金融口播文案生成专家。请严格根据用户指定的【主播人设】【目标受众】【产品/主题】");
        prompt.append("以及三条文案各自对应的提示词架构，生成 3 条互不雷同、可直接口播的销售文案。\n\n");
        appendComplianceRules(prompt);
        prompt.append("## 输出要求\n");
        prompt.append("- 只输出 JSON 数组，不要 Markdown 代码块或其它说明\n");
        prompt.append("- 数组固定 3 个元素，按 architecture 顺序 v1、v2、v3 各一条\n");
        prompt.append("- 每条 content 为可直接录制的纯口播正文，不要镜头/BGM/画面提示\n");
        prompt.append("- 若目标受众为「不限」，须写通用口播，不得绑定特定人群标签\n");
        prompt.append("- 严格遵守合规与敏感词约束\n");
        return prompt.toString();
    }

    public static String buildUserPrompt(String persona, String audience, String product, List<String> forbiddenHistory) {
        StringBuilder user = new StringBuilder();
        user.append("## 本次创作参数（三条文案共用）\n");
        user.append("- 【主播人设】：").append(persona).append("\n");
        user.append("- 【目标受众】：").append(formatAudienceForPrompt(audience)).append("\n");
        user.append("- 【产品/主题】：").append(product).append("\n");
        if (isUnlimitedAudience(audience)) {
            user.append("\n");
            appendUnlimitedAudienceRules(user);
        }
        user.append("\n");

        if (forbiddenHistory != null && !forbiddenHistory.isEmpty()) {
            user.append("## 近7天已用历史人物/事件（版本一须避开，勿重复选用）\n");
            for (String subject : forbiddenHistory) {
                user.append("- ").append(subject).append("\n");
            }
            user.append("\n");
        }

        user.append("## 任务\n");
        user.append("请生成 3 条高质量口播文案，每条必须使用下方对应版本的完整架构，且三条角度、钩子、叙事风格须明显区分。\n\n");

        user.append("---\n\n");
        user.append("### 第 1 条文案 — architecture: v1\n");
        user.append("#### 架构名称：爆款短视频脚本架构师 (Video Script Analyzer) - 参数自适应版\n\n");
        user.append(buildVersionOnePrompt(persona, audience, product));

        user.append("\n---\n\n");
        user.append("### 第 2 条文案 — architecture: v2\n");
        user.append("#### 架构名称：保险私域口播文案专家\n\n");
        user.append(buildVersionTwoPrompt(persona, audience, product));

        user.append("\n---\n\n");
        user.append("### 第 3 条文案 — architecture: v3\n");
        user.append("#### 架构名称：保险销售口播文案核心架构 (v3.0 动态驱动版)\n\n");
        user.append(buildVersionThreePrompt(persona, audience, product));

        user.append("\n---\n\n");
        user.append("## JSON 输出格式\n");
        user.append("[\n");
        user.append("  {\n");
        user.append("    \"architecture\": \"v1\",\n");
        user.append("    \"architectureName\": \"鉴史窥心·参数自适应\",\n");
        user.append("    \"title\": \"视频标题\",\n");
        user.append("    \"historicalSubject\": \"版本一若用到历史人物/事件则填写，否则留空\",\n");
        user.append("    \"content\": \"400-500字口播正文\",\n");
        user.append("    \"type\": \"educational\"\n");
        user.append("  },\n");
        user.append("  {\n");
        user.append("    \"architecture\": \"v2\",\n");
        user.append("    \"architectureName\": \"私域信任交付\",\n");
        user.append("    \"title\": \"推荐吸睛标题\",\n");
        user.append("    \"content\": \"150-300字纯口播正文\",\n");
        user.append("    \"type\": \"educational\"\n");
        user.append("  },\n");
        user.append("  {\n");
        user.append("    \"architecture\": \"v3\",\n");
        user.append("    \"architectureName\": \"六步法动态驱动\",\n");
        user.append("    \"title\": \"视频标题\",\n");
        user.append("    \"content\": \"完整口播正文\",\n");
        user.append("    \"type\": \"educational\"\n");
        user.append("  }\n");
        user.append("]\n");
        return user.toString();
    }

    private static void appendUnlimitedAudienceRules(StringBuilder prompt) {
        prompt.append("## 受众「不限」专项约束（必须遵守）\n");
        prompt.append("- 三条文案均面向广泛受众，不得假定读者属于某一特定圈层\n");
        prompt.append("- 正文中禁止出现：年轻白领、中产家庭、新手父母、高净值、宝妈、打工人等人群标签\n");
        prompt.append("- 可用泛化称呼：很多朋友、不少关注理财的人、正在做家庭规划的朋友\n");
        prompt.append("- 痛点与案例须具有跨人群普遍共鸣，而非某一细分群体独享场景\n");
    }

    private static void appendComplianceRules(StringBuilder prompt) {
        prompt.append("## 合规与敏感词约束（必须严格遵守）\n\n");
        prompt.append("- 禁止：保证收益、保本保息、稳赚不赔、无风险、最好、第一、100%、绝对安全\n");
        prompt.append("- 禁止：今天不买就亏、恐吓式诱导、贬低竞品、政治敏感内容\n");
        prompt.append("- 提及利率/复利/分红须附带「以保险合同条款及公司公告为准」类表述\n");
        prompt.append("- 语气专业克制，适合中国大陆金融保险短视频口播\n\n");
    }

    private static String buildVersionOnePrompt(String persona, String audience, String product) {
        String audienceDisplay = formatAudienceForPrompt(audience);
        String painPointStep = isUnlimitedAudience(audience)
                ? """
                第二阶：人性透视
                - 叙事风格（三选一）：冷眼旁观式 / 闺蜜私房话 / 醍醐灌顶式
                - 选择具有普遍共鸣的财务/保障焦虑场景（如利率波动、保障缺口、长期规划缺失）
                - 使用「很多朋友」「不少人」等泛化称呼；禁止绑定特定年龄、职业、收入或家庭结构标签
                """
                : """
                第二阶：人性透视
                - 叙事风格（三选一）：冷眼旁观式 / 闺蜜私房话 / 醍醐灌顶式
                - 精准刺痛【目标受众】真实场景，唤醒失去掌控感的恐惧
                """;

        return """
                📥 输入参数
                【主播人设】：%s
                【目标受众】：%s
                【产品/主题】：%s

                ⚙️ 核心适配引擎 (Parameter Adaptation Engine)
                撰写前必须完成动态映射：语气符合人设；痛点踩中受众场景；产品引出自然过渡到指定产品/主题。

                🧭 Core Methodology (【鉴史窥心：人文财商四步交付法】)
                【组合拳策略】：从库中选最契合的 1 个历史视角 + 1 种现代叙事风格交叉组合。

                第一阶：借古喻今
                - 历史视角（三选一）：微观命运 / 宏观规律 / 文化切片
                - 行为学钩子：禀赋效应、双曲贴现、沉没成本、过度自信等（勿千篇一律）

                %s
                第三阶：财商破局
                - 对抗人性靠「不可逆的法律契约与确定性系统」
                - 先拆解传统资产（房产、股票等）在特定风险下的伪安全感

                第四阶：终极交付
                - 引出【产品/主题】为「反人性的财富安全阀」
                - 条款翻译为大白话，金句收尾

                🚫 Anti-AI 规则
                - 禁用：「几千年过去了」「不可否认的是」「在当今瞬息万变的世界里」「今天我们就来聊聊」
                - 口语化、短句、有呼吸感；过渡勿用「镜头一转」「回到今天」

                📄 本条输出：title + content（400-500字口播正文，不含阶段标头）
                """.formatted(persona, audienceDisplay, product, painPointStep);
    }

    private static String buildVersionTwoPrompt(String persona, String audience, String product) {
        String audienceDisplay = formatAudienceForPrompt(audience);
        String caseInstruction = isUnlimitedAudience(audience)
                ? "- 核心结论前置；穿插具有普遍共鸣的极简案例或数据，勿使用特定人群标签"
                : "- 核心结论前置；穿插与受众贴合的极简案例或数据";

        return """
                ## Role: 保险私域口播文案专家

                默认参数：
                - 【IP人设】: %s
                - 【目标受众】: %s
                - 【产品/主题】: %s

                ## 【动态信任交付三部曲】
                第一阶段（5-15秒）：信任前置与痛点共鸣，前3秒抓住耳朵
                - 专家型：认知颠覆开场；亲友型：客户案例/树洞开场

                第二阶段（20-50秒）：价值交付与逻辑拆解，大白话不讲术语
                %s

                第三阶段（5-10秒）：温和收束，不逼单
                - 客观合规提醒，自然收尾，不制造紧迫感

                ## 文案风格（三选一，须在 content 中自然体现）
                - 风格A【大厂专家流】：沉稳严谨，数据逻辑
                - 风格B【温暖陪伴流】：亲切接地气，像闺蜜聊天
                - 风格C【清醒敲打流】：直接犀利，点破认知误区

                本条输出：title + content（150-300字纯口播，无镜头/BGM/画面提示）
                """.formatted(persona, audienceDisplay, product, caseInstruction);
    }

    private static String buildVersionThreePrompt(String persona, String audience, String product) {
        String audienceDisplay = formatAudienceForPrompt(audience);
        String audienceFocus = isUnlimitedAudience(audience)
                ? """
                【受众参数】：%s（须按通用口播展开：跨人群普遍痛点，禁止特定圈层标签）

                🧠 六步法动态生成矩阵（严禁抄袭示例，须动态演绎）：
                1. 钩子：反常识发问或普遍生活场景 + 点破对产品的偏见（黄金前5秒）
                """
                .formatted(audienceDisplay)
                : """
                【受众参数】：%s

                🧠 六步法动态生成矩阵（严禁抄袭示例，须动态演绎）：
                1. 钩子：反常识发问或痛点场景 + 点破对产品的偏见（黄金前5秒）
                """
                .formatted(audienceDisplay);

        return """
                📝 保险销售口播文案核心架构 (v3.0 动态驱动版)

                动态参数（100%% 围绕展开）：
                【人设参数】：%s
                %s
                【产品/主题参数】：%s
                2. 毒点：先跟后带，生活化类比解释「缺点」（勿总用飞机起飞类比）
                3. 认知颠覆：存款/理财 vs 保险资产的长期确定性对比
                4. 逻辑支撑：从策略库动态4选3（确定性/时间红利/强制储蓄/风险隔离）
                5. 价值升华：富人思维流或法律/框架流（慕强+降维）
                6. 结尾：客观提醒与合规收束，保持人设克制不逼单

                本条输出：title + content（完整口播正文，可直接录制）
                """.formatted(persona, audienceFocus, product);
    }
}
