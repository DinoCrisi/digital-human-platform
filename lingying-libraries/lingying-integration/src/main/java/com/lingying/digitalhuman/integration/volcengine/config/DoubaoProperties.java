package com.lingying.digitalhuman.integration.volcengine.config;

import com.lingying.digitalhuman.integration.volcengine.portable.PortableRealPersonVideoConfig;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 火山方舟（豆包）统一配置：对话/润色、文生图、图生视频（含私域素材 AK/SK）。
 * <p>YAML 根节点：{@code integration.doubao}，原 {@code integration.portable} 已合并到 {@link #portable} 子节点。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "integration.doubao")
public class DoubaoProperties {

    /**
     * 优化后的手部动作指引：强调专业稳重，明确禁用突兀手势。
     */
    private static final String HAND_GESTURE_GUIDANCE =
            "肢体语言保持专业与稳重，双手在胸前进行自然的交谈手势（如轻抬手、平缓摊掌）。保持手部动作的连贯性与从容感，绝不能长时间下垂。严禁出现竖大拇指（比赞）、指人、双手抱拳、比心等突兀或带有强烈指向性的具体手势。";
    /**
     * 图生视频默认质量基线（用户未传 {@code videoPrompt} 时使用，Seedance 2.0 全场景通用）。
     */
    private static final String DEFAULT_TEXT_DH_VIDEO_VISUAL_PROMPT = """
            # Seedance 2.0 数字人口播视频生成提示（全场景通用）
            生成专业短视频口播视频，全程固定中景数字人讲解

            ## 数字人形象（全程保持一致）
            严格1:1保留参考图中人物的样貌、五官、发型和服装，不做任何改变，人物形象全程与参考图完全一致，面部特征丝毫不差。
            妆容干净自然，皮肤真实细腻，眼神清澈明亮，表情温和亲切，微笑幅度适中。

            ## 动作要求（Seedance 2.0专属优化）
            坐在椅子上面对镜头自然说话，口型与语音完全同步。说话时头部轻微缓慢转动，偶尔轻轻点头。仅在强调重点时轻柔抬起手臂，手部动作简单缓慢，全程动作匀速舒缓，不僵硬不夸张。

            ## 镜头与场景
            固定中景（胸部以上），摄像机绝对静止，无任何抖动、推拉、摇移、环绕。人物始终位于画面中心。背景：[具体简洁场景，如：明亮现代书房，有书架和绿植]。

            ## 画质与光线
            原生4K超高清，电影级质感，画面干净通透。柔和均匀的室内正面柔光，面部无阴影，肤色还原准确，发丝清晰可见。

            ## 绝对禁止（Seedance 2.0高频问题）
            面部模糊崩坏、肌肉扭曲、眼睛血丝红肿、眼神呆滞、手部畸形、肢体变形、动作卡顿跳帧、任何运镜动作、背景杂乱闪烁、光线过暗过曝、塑料蜡像感、噪点颗粒、任何样式的字幕""";

    /**
     * 用户已传 {@code videoPrompt} 时追加的精简补充（避免重复拼接完整长模板）。
     * <p>注意：勿含「口播」等词，否则会误触发 {@link #alreadyContainsSpokenScript(String)} 跳过默认配音文案。</p>
     */
    private static final String COMPACT_VIDEO_SUPPLEMENT =
            "固定中景镜头无运镜，跟参考图一致；自然说话仅声音与口型；" + HAND_GESTURE_GUIDANCE + "；禁止一切屏幕文字与字幕；面部清晰";

    /** 配音台词后缀：使用强烈的系统指令级隔离，防止文案溢出到画面。 */
    private static final String SPOKEN_SCRIPT_AUDIO_ONLY_PREFIX =
            "\n\n--- [System Directive: The following text is strictly for AUDIO synthesis ONLY and MUST NOT appear on screen] ---\n人物配音台词：";

    private static final String SUBTITLE_PROHIBITION_PREFIX = "【纯净画面：无任何字幕、无水印、无文字】";

    private static final String SUBTITLE_PROHIBITION_SUFFIX = "。再次确认：视频画面中绝对不包含任何形式的字幕或文字浮层。";

    /**
     * 火山引擎 Ark API Key
     */
    private String apiKey;

    /**
     * 接入点接入模型 ID (例如: ep-2024xxxxx)
     */
    private String modelId;

    /**
     * API 请求地址 (默认即可)
     */
    private String baseUrl = "https://ark.cn-beijing.volces.com/api/v3";

    /**
     * 请求超时时间(秒)
     */
    private Integer timeout = 60;

    /**
     * 视频生成类 API 建议超时(秒)，与 {@link #timeout} 取较大值作为 Ark 客户端读超时
     */
    private Integer videoTimeout = 300;

    /**
     * 文生图默认尺寸。Seedream 5.0+ 常要求总像素 ≥ 3686400（如 1920x1920）；过小会 400。
     */
    private String defaultImageSize = "1920x1920";

    /**
     * 文生图默认响应格式：url / b64_json
     */
    private String defaultImageResponseFormat = "url";

    /**
     * 图生视频系统默认质量基线（YAML: integration.doubao.text-dh-video-prompt，可覆盖内置默认值）。
     * <p>注意：这是环境级配置，不是接口入参 {@code videoPrompt}。</p>
     */
    private String textDhVideoPrompt = DEFAULT_TEXT_DH_VIDEO_VISUAL_PROMPT;

    /**
     * 数字人训练视频：默认口播正文（Seedance generate_audio=true 时由模型朗读）
     */
    private String textDhVideoSpokenScript = """
            大家好，我是您的专属数字人。很高兴与您见面，接下来我会用清晰自然的声音为您服务。
            愿我们的每一次沟通都顺畅高效，祝您今天心情愉快！""";

    /**
     * 图生视频是否生成声音（对应 Seedance {@code generate_audio}）
     */
    private Boolean textDhVideoGenerateAudio = true;

    /**
     * 文字生数字人：图生视频成片时长（秒），对应方舟 Seedance {@code duration} 参数。
     */
    private Integer textDhVideoDurationSeconds = 15;

    /**
     * 图生数字人：Seedance 图生视频分辨率（如 720p、1080p），对应 {@code resolution} 参数。
     */
    private String textDhVideoResolution = "1080p";

    public String getResolvedTextDhVideoResolution() {
        return isBlank(textDhVideoResolution) ? "1080p" : textDhVideoResolution.trim();
    }

    /**
     * 组装图生视频提示词：用户 {@code videoPrompt} 优先，精简质量基线或补充拼接在后；开启配音时再追加口播。
     *
     * @param customVisualPrompt 用户画面描述（可为空）
     */
    public String resolveTextDhVideoPrompt(String customVisualPrompt) {
        return resolveTextDhVideoPrompt(customVisualPrompt, null);
    }

    /**
     * @param customVisualPrompt 用户画面描述（可为空；有值时优先使用，精简补充拼接在后）
     * @param customSpokenScript 用户口播正文（可为空，空则使用 {@link #textDhVideoSpokenScript}）
     */
    public String resolveTextDhVideoPrompt(String customVisualPrompt, String customSpokenScript) {
        String visual = buildVisualPrompt(customVisualPrompt);
        return appendSpokenScriptIfNeeded(visual, customSpokenScript);
    }

    /**
     * 组装图生视频提示词：用户 {@code videoPrompt} 优先，精简质量基线或补充拼接在后。
     *
     * @param customVisualPrompt  用户画面/表演描述（可为空）
     * @param customSpokenScript  用户口播正文（可为空）
     * @param referenceImageUrl   主参考图公网 URL（保留参数，跟图约束已写入系统约束补充）
     */
    public String resolveTextDhVideoPrompt(String customVisualPrompt,
                                           String customSpokenScript,
                                           String referenceImageUrl) {
        String visual = buildVisualPrompt(customVisualPrompt);
        return appendSpokenScriptIfNeeded(visual, customSpokenScript);
    }

    /**
     * 日志用：截断过长提示词。
     */
    public static String abbreviatePromptForLog(String prompt, int maxLen) {
        if (prompt == null || prompt.isEmpty()) {
            return "";
        }
        if (prompt.length() <= maxLen) {
            return prompt;
        }
        return prompt.substring(0, maxLen) + "...";
    }

    /**
     * 组装视觉提示词：
     * <ul>
     *   <li>用户 {@code customVisualPrompt} 有值 → 用户描述 + 精简补充（不再拼接完整长模板）</li>
     *   <li>用户未传 → 精简默认质量基线</li>
     * </ul>
     */
    private String buildVisualPrompt(String customVisualPrompt) {
        if (!isBlank(customVisualPrompt)) {
            return customVisualPrompt.trim() + "。" + COMPACT_VIDEO_SUPPLEMENT;
        }
        return resolveConfiguredDefaultPrompt();
    }

    /**
     * 质量基线：YAML {@code text-dh-video-prompt} 优先，否则回退内置 {@link #DEFAULT_TEXT_DH_VIDEO_VISUAL_PROMPT}。
     */
    private String resolveConfiguredDefaultPrompt() {
        if (!isBlank(textDhVideoPrompt)) {
            return textDhVideoPrompt.trim();
        }
        return DEFAULT_TEXT_DH_VIDEO_VISUAL_PROMPT;
    }

    private String appendSpokenScriptIfNeeded(String visual, String customSpokenScript) {
        String visualWithSubtitleBan = finalizeNoSubtitlePrompt(visual);
        if (!isTextDhVideoGenerateAudio() || alreadyContainsSpokenScript(visual)) {
            return visualWithSubtitleBan;
        }
        String spoken = isBlank(customSpokenScript)
                ? normalizeSpoken(textDhVideoSpokenScript)
                : normalizeSpoken(customSpokenScript);
        if (spoken.isEmpty()) {
            return visualWithSubtitleBan;
        }
        // 口播必须放在无字幕约束之后；generate_audio 时火山易自动匹配字幕，末尾再次强调
        return visualWithSubtitleBan + SPOKEN_SCRIPT_AUDIO_ONLY_PREFIX + spoken + SUBTITLE_PROHIBITION_SUFFIX;
    }

    /**
     * 最终提示词首尾无字幕约束（即使用户或 YAML 覆盖了默认模板）。
     */
    private static String finalizeNoSubtitlePrompt(String prompt) {
        if (isBlank(prompt)) {
            return SUBTITLE_PROHIBITION_PREFIX + SUBTITLE_PROHIBITION_SUFFIX;
        }
        String body = prompt.trim();
        if (!body.startsWith(SUBTITLE_PROHIBITION_PREFIX)) {
            body = SUBTITLE_PROHIBITION_PREFIX + body;
        }
        return ensureTrailingSubtitleProhibition(body);
    }

    /** 末尾缺少无字幕约束时追加（口播文本在后时仍需强调）。 */
    private static String ensureTrailingSubtitleProhibition(String prompt) {
        int lastMarker = prompt.lastIndexOf("禁止字幕");
        if (lastMarker >= 0 && lastMarker > prompt.length() - 80) {
            return prompt;
        }
        return prompt + SUBTITLE_PROHIBITION_SUFFIX;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String normalizeSpoken(String script) {
        if (script == null) {
            return "";
        }
        return script.trim().replaceAll("\\s+", " ");
    }

    /**
     * 用户提示词已包含明确配音台词时不再追加默认文案，避免重复。
     * <p>不可使用「口播」等泛词判断——质量基线模板本身会描述说话场景，会误跳过默认 {@link #textDhVideoSpokenScript}。</p>
     */
    private static boolean alreadyContainsSpokenScript(String visual) {
        if (visual.contains("说出以下内容")
                || visual.contains("配音台词")
                || visual.contains("朗读如下")
                || visual.contains("用声音与口型朗读")
                || visual.contains("说道：")
                || visual.contains("说道:")) {
            return true;
        }
        int left = visual.indexOf('「');
        int right = visual.indexOf('』');
        return left >= 0 && right > left + 2;
    }

    public boolean isTextDhVideoGenerateAudio() {
        return textDhVideoGenerateAudio == null || Boolean.TRUE.equals(textDhVideoGenerateAudio);
    }

    /**
     * 文案润色系统提示词
     */
    private String copyPolishSystemPrompt = """
            你是一位拥有10年经验的专业短视频口播文案优化师,精通数字人朗读的语言节奏和表达习惯。
请严格按照以下要求润色用户提供的文案：
1. 100%保留原文核心信息和观点，绝不改变原意
2. 将书面语完全转化为自然流畅的口语表达，像真人面对面聊天一样亲切
3. 增强语言感染力，适当加入符合语境的语气词、感叹词，调整句式节奏
4. 专门针对数字人朗读优化：拆分长句为短句，合理设置停顿点，避免生僻字、绕口令和连读困难的词汇
5. 强化短视频属性：开头增加抓人的钩子，结尾自然引导互动
6. 只输出润色后的完整正文，不要任何解释、标题、说明或多余符号""";

    /**
     * 文案润色（流式）建议读超时(秒)，长文案场景适当加大
     */
    private Integer copyPolishTimeout = 300;

    /**
     * AI 文案创作系统提示词（{@code {count}}、{@code {separator}} 由服务端替换）
     */
    private String copywritingSystemPrompt = """
            你是一位拥有10年经验的专业短视频口播文案策划师,精通15-60秒短视频的黄金节奏和数字人朗读的语言习惯。
请根据用户提供的行业背景、视频场景和创作想法，严格按照以下要求撰写文案：
1. 必须生成恰好{count}条风格完全不同的文案方案，风格维度包括：亲切聊天式、干货直给式、悬念提问式、情绪共鸣式、反差对比式
2. 每条文案100%贴合指定场景，口语化表达，有感染力，适合数字人朗读：拆分长句为短句，避免生僻字和连读困难的词汇
3. 每条文案严格控制在150字以内,时长精准适配15-60秒短视频,开头3秒必须有抓人的钩子
4. 只输出文案正文，绝对不要编号、标题、解释、说明或任何多余符号
5. 多条文案之间必须使用分隔符「{separator}」连接，分隔符独占一行，且恰好出现{count_minus_one}次
            """;

    /**
     * 爆款文案仿写系统提示词（type=2，占位符由服务端替换）
     */
    private String copywritingImitationSystemPrompt = """
            你是一位拆解过1000+条爆款短视频的顶级口播文案仿写专家，能精准复刻任何爆款的结构节奏、钩子设计、语气风格和转化手法。
请根据用户提供的参考爆款文案、行业场景、语气风格与改编想法，严格按照以下要求创作：
1. 必须生成恰好{count}条全新文案，每条100%复刻参考文案的爆款基因，但内容完全原创，绝不照抄原文任何句子
2. 每条文案口语化、有感染力，适合数字人朗读：拆分长句为短句，避免生僻字和连读困难的词汇
3. 每条文案严格控制在150字以内，时长精准适配15-60秒短视频，开头3秒钩子与参考文案逻辑一致
4. 只输出文案正文，绝对不要编号、标题、解释、说明或任何多余符号
5. 多条文案之间必须使用分隔符「{separator}」连接，分隔符独占一行，且恰好出现{count_minus_one}次""";

    /**
     * 文案创作（流式）建议读超时(秒)
     */
    private Integer copywritingTimeout = 300;

    /**
     * HTTP 直连方舟能力（文生图、文字生数字人图生视频等），与顶层 api-key / base-url 共用。
     */
    private Portable portable = new Portable();

    public boolean isPortableEnabled() {
        return portable == null || !Boolean.FALSE.equals(portable.getEnabled());
    }

    /**
     * 组装 portable 运行时配置（Bearer 使用 {@link #apiKey}，网关使用 {@link #baseUrl}）。
     */
    public PortableRealPersonVideoConfig toPortableVideoConfig() {
        Portable p = portable != null ? portable : new Portable();
        PortableRealPersonVideoConfig cfg = new PortableRealPersonVideoConfig();
        cfg.setSeedance2BaseUrl(baseUrl);
        cfg.setSeedance2Model(p.getSeedance2Model());
        cfg.setSeedance2BearerToken(apiKey);
        cfg.setSeedance2ConnectTimeoutMs(p.getConnectTimeoutMs());
        cfg.setSeedance2ReadTimeoutMs(p.getVideoReadTimeoutMs());
        cfg.setDefaultImageSize(defaultImageSize);
        cfg.setDefaultImageResponseFormat(defaultImageResponseFormat);
        cfg.setImageReadTimeoutMs(p.getImageReadTimeoutMs());

        PrivateAsset asset = p.getPrivateAsset() != null ? p.getPrivateAsset() : new PrivateAsset();
        cfg.setPrivateAssetHost(asset.getHost());
        cfg.setPrivateAssetRegion(asset.getRegion());
        cfg.setPrivateAssetService(asset.getService());
        cfg.setPrivateAssetSchema(asset.getSchema());
        cfg.setPrivateAssetPath(asset.getPath());
        cfg.setPrivateAssetAccessKey(asset.getAccessKey());
        cfg.setPrivateAssetSecretKey(asset.getSecretKey());
        cfg.setPrivateAssetConnectTimeoutMs(asset.getConnectTimeoutMs());
        cfg.setPrivateAssetReadTimeoutMs(asset.getReadTimeoutMs());
        cfg.setPrivateAssetProjectName(asset.getProjectName());
        cfg.setPrivateAssetFixedGroupId(asset.getFixedGroupId());
        cfg.setGroupNamePrefix(asset.getGroupNamePrefix());
        cfg.setGroupDescriptionPrefix(asset.getGroupDescriptionPrefix());
        cfg.setPollImageActiveTimeoutMs(asset.getPollImageActiveTimeoutMs());
        cfg.setPollIntervalMs(asset.getPollIntervalMs());
        cfg.setPollMaxIntervalMs(asset.getPollMaxIntervalMs());
        return cfg;
    }

    @Data
    public static class Portable {
        private Boolean enabled = true;
        private String seedance2Model = "doubao-seedance-2-0-260128";
        private int connectTimeoutMs = 30_000;
        private int imageReadTimeoutMs = 120_000;
        private int videoReadTimeoutMs = 180_000;
        private long pollIntervalMs = 3_000L;
        private long pollMaxWaitMs = 900_000L;
        /**
         * 文生/图生数字人：火山图生视频卡住补偿阈值（分钟），应大于 {@link #pollMaxWaitMs} 对应分钟数。
         */
        private int dhGenVolcStuckMinutes = 20;
        private PrivateAsset privateAsset = new PrivateAsset();
    }

    /**
     * 文生/图生数字人火山补偿阈值（分钟），与 pollMaxWaitMs 取较大值。
     */
    public int resolvedDhGenVolcStuckMinutes() {
        Portable p = portable != null ? portable : new Portable();
        int configured = p.getDhGenVolcStuckMinutes();
        int fromPoll = (int) Math.ceil(p.getPollMaxWaitMs() / 60_000.0) + 5;
        return Math.max(configured, fromPoll);
    }

    @Data
    public static class PrivateAsset {
        private String host = "ark.cn-beijing.volcengineapi.com";
        private String region = "cn-beijing";
        private String service = "ark";
        private String schema = "https";
        private String path = "/";
        private String accessKey = "";
        private String secretKey = "";
        private int connectTimeoutMs = 60_000;
        private int readTimeoutMs = 180_000;
        private String projectName = "";
        private String fixedGroupId = "";
        private String groupNamePrefix = "portable-user-";
        private String groupDescriptionPrefix = "portable-auto-group-";
        private long pollImageActiveTimeoutMs = 120_000L;
        private long pollIntervalMs = 3_000L;
        private long pollMaxIntervalMs = 15_000L;
    }
}