package com.lingying.digitalhuman.web.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.vo.DouyinVideoData;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.WaitUntilState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 注意：请确保你的项目中正确导入了 BusinessException 类
// import com.lingying.digitalhuman.core.exception.BusinessException;

/**
 * 抖音视频数据抓取工具类 - JS引擎直取终极版 (Java 版 - 适配 Linux Docker 环境 & 链接校验)
 */
public class DouyinScraper {

    // 复用 ObjectMapper 提高性能
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 抓取指定抖音链接或分享口令的视频统计数据
     *
     * @param rawInput 抖音分享文本或直接的视频链接
     * @return 包含视频统计信息的 DouyinVideoData 对象
     */
    public static DouyinVideoData fetchVideoData(String rawInput) {
        // 1. 提取文本中的 URL
        String targetUrl = extractUrlFromText(rawInput);

        // 2. 基础链接格式校验
        if (targetUrl == null || targetUrl.isEmpty() || !targetUrl.startsWith("http")) {
            // 根据你的需求，抛出 BusinessException 异常
            throw BusinessException.error("解析失败：无法从输入内容中提取到有效的网址链接，请提供包含链接的分享文案。");
        }

        // 3. 抖音域名合法性校验（严格限制）
        if (!isDouyinUrl(targetUrl)) {
            throw BusinessException.error("解析失败：仅支持抖音APP生成的分享短链接（例如包含 v.douyin.com 的链接），不支持网页版或其他链接。");
        }

        try (Playwright playwright = Playwright.create()) {
            // 【针对 Docker 环境的参数优化】：去除沙盒限制，去除自动化特征
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(true)
                    .setArgs(java.util.Arrays.asList(
                            "--no-sandbox",
                            "--disable-setuid-sandbox",
                            "--disable-blink-features=AutomationControlled",
                            "--disable-infobars"
                    )));

            BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                    .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"));

            // 【防风控伪装 - 核心修复】：去除无头特征并伪装成 Windows 系统，防止 Docker Linux 被识破
            context.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined});");
            context.addInitScript("Object.defineProperty(navigator, 'plugins', {get: () => [1, 2, 3, 4, 5]});");
            context.addInitScript("window.chrome = { runtime: {} };");
            context.addInitScript("Object.defineProperty(navigator, 'platform', {get: () => 'Win32'});");
            context.addInitScript("Object.defineProperty(navigator, 'languages', {get: () => ['zh-CN', 'zh', 'en']});");
            context.addInitScript("const getParameter = WebGLRenderingContext.getParameter;\n" +
                    "WebGLRenderingContext.prototype.getParameter = function(parameter) {\n" +
                    "  if (parameter === 37445) return 'Intel Inc.';\n" +
                    "  if (parameter === 37446) return 'Intel Iris OpenGL Engine';\n" +
                    "  return getParameter(parameter);\n" +
                    "};");

            Page page = context.newPage();
            page.setDefaultTimeout(30000);

            // 【双管齐下】：创建一个线程安全的列表，用于拦截后台可能悄悄发出的 API 数据
            List<String> interceptedJsonBlocks = new CopyOnWriteArrayList<>();
            page.onResponse(response -> {
                String url = response.url();
                if (url.contains("aweme/v1/web/aweme/detail") || url.contains("aweme/detail")) {
                    try {
                        interceptedJsonBlocks.add(response.text());
                    } catch (Exception e) {
                        // 忽略解析错误
                    }
                }
            });

            try {
                // 1. 访问目标 URL
                page.navigate(targetUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));

                // 2. 核心：给抖音短链接重定向和 JS 渲染留出 2.5 秒的缓冲时间
                page.waitForTimeout(2500);

                String finalUrl = page.url();
                System.out.println("【调试】最终重定向网址: " + finalUrl);

                if (finalUrl.contains("sec.douyin.com") || finalUrl.contains("verify")) {
                    System.err.println("【警告】遭遇抖音安全验证，本次请求被拦截！建议更换服务器 IP 稍后再试。");
                    // 这里也可以选择抛出异常：throw BusinessException.error("触发抖音安全验证，获取视频数据失败，请稍后重试");
                    return null;
                }

                // 3. 获取视频真实 ID
                String videoId = extractVideoId(finalUrl);
                if (!videoId.isEmpty()) {
                    System.out.println("【调试】精准提取到视频ID: " + videoId);
                }

                // 4. 【核心突破】：放弃正则解析 HTML，直接向浏览器引擎索要全局 JS 变量！
                List<String> jsonBlocks = extractDataDirectlyFromBrowser(page);

                // 加上之前 API 监听拦截到的数据包
                jsonBlocks.addAll(interceptedJsonBlocks);

                if (jsonBlocks.isEmpty()) {
                    System.err.println("抓取失败：未能从浏览器内存或后台请求中提取到任何数据。");
                    return null;
                }

                JsonNode finalVideoNode = null;

                // 5. 启动雷达扫描，在所有拿到的 JSON 块中锁定视频节点
                for (String jsonStr : jsonBlocks) {
                    try {
                        JsonNode rootNode = MAPPER.readTree(jsonStr);
                        List<JsonNode> candidates = new ArrayList<>();

                        if (!videoId.isEmpty()) {
                            findCandidates(rootNode, videoId, candidates);
                        } else {
                            JsonNode anyNode = findAnyVideoNode(rootNode);
                            if (anyNode != null) candidates.add(anyNode);
                        }

                        if (!candidates.isEmpty()) {
                            finalVideoNode = evaluateCandidates(candidates);
                            if (finalVideoNode != null) break;
                        }
                    } catch (Exception e) {
                        // 忽略单个块的解析异常
                    }
                }

                if (finalVideoNode != null) {
                    System.out.println("【调试】成功锁定视频核心数据节点！正在解析属性...");
                    DouyinVideoData data = new DouyinVideoData();

                    if (videoId.isEmpty()) {
                        videoId = getAsString(finalVideoNode, "aweme_id", "awemeId", "item_id", "itemId");
                    }
                    data.setVideoId(videoId);

                    JsonNode statsNode = finalVideoNode.has("statistics") ? finalVideoNode.get("statistics") : finalVideoNode.get("stats");
                    if (statsNode != null) {
                        data.setPlayCount(getAsLong(statsNode, "play_count", "playCount", "views"));
                        data.setDiggCount(getAsLong(statsNode, "digg_count", "diggCount", "like_count", "likeCount"));
                        data.setCommentCount(getAsLong(statsNode, "comment_count", "commentCount"));
                        data.setShareCount(getAsLong(statsNode, "share_count", "shareCount"));
                        data.setCollectCount(getAsLong(statsNode, "collect_count", "collectCount"));
                    }

                    data.setCoverUrl(extractCoverUrl(finalVideoNode));
                    data.setAuthorName(extractAuthorName(finalVideoNode));
                    data.setCreateTime(extractCreateTime(finalVideoNode));

                    return data;
                } else {
                    System.err.println("解析失败：数据块提取成功，但雷达扫描未能在 JSON 树中找到目标视频的完整数据。");
                    try {
                        // 保留截屏功能，便于排查线上 Linux 偶发的页面变动
                        page.screenshot(new Page.ScreenshotOptions().setPath(java.nio.file.Paths.get("debug-error.png")));
                        System.out.println("【调试】已将错误现场截图保存至 /workspace/debug-error.png");
                    } catch (Exception ex) {
                        System.err.println("截图失败: " + ex.getMessage());
                    }
                }

            } catch (Exception e) {
                System.err.println("抓取过程中发生异常: " + e.getMessage());
                e.printStackTrace();
            } finally {
                browser.close();
            }
        }
        return null;
    }

    /**
     * 判断提取出的 URL 是否是合法的抖音链接
     */
    private static boolean isDouyinUrl(String url) {
        if (url == null) return false;
        // 严格匹配：仅允许抖音 APP 分享生成的短链接 v.douyin.com
        return url.contains("v.douyin.com");
    }

    /**
     * 【降维打击】：直接在浏览器内执行 JS，把内存中解析好的全局数据变量偷出来
     */
    private static List<String> extractDataDirectlyFromBrowser(Page page) {
        List<String> blocks = new ArrayList<>();
        try {
            String routerData = (String) page.evaluate("() => { try { return window._ROUTER_DATA ? JSON.stringify(window._ROUTER_DATA) : null; } catch(e) { return null; } }");
            if (routerData != null) blocks.add(routerData);

            String renderData = (String) page.evaluate("() => { try { let el = document.getElementById('RENDER_DATA'); return el ? decodeURIComponent(el.innerText) : null; } catch(e) { return null; } }");
            if (renderData != null) blocks.add(renderData);

            String ssrData = (String) page.evaluate("() => { try { let el = document.getElementById('douyin_web_SSR'); return el ? decodeURIComponent(el.innerText) : null; } catch(e) { return null; } }");
            if (ssrData != null) blocks.add(ssrData);

        } catch (Exception e) {
            System.out.println("【调试】JS 变量提取失败: " + e.getMessage());
        }
        return blocks;
    }

    private static String extractUrlFromText(String text) {
        Pattern pattern = Pattern.compile("(https?://[-A-Za-z0-9+&@#/%?=~_|!:,.;]+[-A-Za-z0-9+&@#/%=~_|])");
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    private static long getAsLong(JsonNode node, String... keys) {
        for (String key : keys) {
            if (node.has(key) && !node.get(key).isNull()) {
                return node.get(key).asLong(0);
            }
        }
        return 0;
    }

    private static String getAsString(JsonNode node, String... keys) {
        for (String key : keys) {
            if (node.has(key) && !node.get(key).isNull()) {
                return node.get(key).asText();
            }
        }
        return "";
    }

    private static String extractCoverUrl(JsonNode videoNode) {
        if (videoNode.has("video")) {
            JsonNode videoObj = videoNode.path("video");

            String[] flatKeys = {"originCoverUrlList", "origin_cover_url_list", "coverUrlList", "cover_url_list"};
            for (String fk : flatKeys) {
                JsonNode list = videoObj.path(fk);
                if (list.isArray() && list.size() > 0) {
                    return list.get(0).asText();
                }
            }

            String[] possibleCoverKeys = {"origin_cover", "originCover", "cover"};
            String[] possibleUrlListKeys = {"url_list", "urlList"};
            for (String coverKey : possibleCoverKeys) {
                JsonNode coverNode = videoObj.path(coverKey);
                if (!coverNode.isMissingNode()) {
                    for (String urlListKey : possibleUrlListKeys) {
                        JsonNode urlListNode = coverNode.path(urlListKey);
                        if (urlListNode.isArray() && urlListNode.size() > 0) {
                            return urlListNode.get(0).asText();
                        }
                    }
                }
            }
        }

        if (videoNode.has("images")) {
            JsonNode images = videoNode.path("images");
            if (images.isArray() && images.size() > 0) {
                JsonNode firstImage = images.get(0);
                String[] urlListKeys = {"url_list", "urlList"};
                for (String k : urlListKeys) {
                    JsonNode urlListNode = firstImage.path(k);
                    if (urlListNode.isArray() && urlListNode.size() > 0) {
                        return urlListNode.get(0).asText();
                    }
                }
            }
        }
        return null;
    }

    private static String extractAuthorName(JsonNode videoNode) {
        String[] authorKeys = {"author", "authorInfo", "author_info"};
        String[] nameKeys = {"nickname", "nick_name", "name"};
        for (String ak : authorKeys) {
            JsonNode aNode = videoNode.path(ak);
            if (!aNode.isMissingNode()) {
                for (String nk : nameKeys) {
                    JsonNode nNode = aNode.path(nk);
                    if (!nNode.isMissingNode() && !nNode.isNull()) {
                        return nNode.asText();
                    }
                }
            }
        }
        return "未知作者";
    }

    private static String extractCreateTime(JsonNode videoNode) {
        long ts = getAsLong(videoNode, "create_time", "createTime");
        if (ts > 0) {
            if (ts < 100000000000L) {
                ts *= 1000;
            }
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            return sdf.format(new java.util.Date(ts));
        }
        return "未知时间";
    }

    private static String extractVideoId(String url) {
        Matcher matcher = Pattern.compile("(?:video/|modal_id=|share/video/|episode/|note/|aweme/|item/)(\\d+)").matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    private static void findCandidates(JsonNode node, String targetId, List<JsonNode> candidates) {
        if (node == null) return;
        if (node.isObject()) {
            boolean isCandidate = false;
            String currentId = getAsString(node, "aweme_id", "awemeId", "item_id", "itemId");

            if (targetId.equals(currentId)) {
                isCandidate = true;
            } else {
                Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
                while (fields.hasNext()) {
                    JsonNode val = fields.next().getValue();
                    if (val != null && val.isValueNode() && targetId.equals(val.asText())) {
                        isCandidate = true;
                        break;
                    }
                }
            }

            if (isCandidate) {
                candidates.add(node);
            }

            Iterator<JsonNode> elements = node.elements();
            while (elements.hasNext()) {
                findCandidates(elements.next(), targetId, candidates);
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                findCandidates(child, targetId, candidates);
            }
        }
    }

    private static JsonNode evaluateCandidates(List<JsonNode> candidates) {
        for (JsonNode candidate : candidates) {
            if ((candidate.has("statistics") || candidate.has("stats")) &&
                    (candidate.has("video") || candidate.has("images") || candidate.has("author"))) {
                return candidate;
            }
        }
        for (JsonNode candidate : candidates) {
            if (candidate.has("statistics") || candidate.has("stats") || candidate.has("video") || candidate.has("author")) {
                return candidate;
            }
        }
        for (JsonNode candidate : candidates) {
            if (candidate.has("aweme")) return candidate.get("aweme");
            if (candidate.has("item")) return candidate.get("item");
            if (candidate.has("aweme_detail")) return candidate.get("aweme_detail");
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private static JsonNode findAnyVideoNode(JsonNode root) {
        if (root.isObject()) {
            String currentId = getAsString(root, "aweme_id", "awemeId", "item_id", "itemId");
            if (!currentId.isEmpty() && (root.has("statistics") || root.has("stats")) && (root.has("video") || root.has("images"))) {
                return root;
            }
            Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
            while (fields.hasNext()) {
                JsonNode result = findAnyVideoNode(fields.next().getValue());
                if (result != null) return result;
            }
        } else if (root.isArray()) {
            for (JsonNode child : root) {
                JsonNode result = findAnyVideoNode(child);
                if (result != null) return result;
            }
        }
        return null;
    }

    // ================== 测试方法 ==================
    public static void main(String[] args) {
        // 测试非法链接
        // String shareText = "这是一个无效的淘宝链接 https://m.taobao.com/xxxx";

        // 测试合法链接
        String shareText = "5.69 J@V.yT xFH:/ 01/15 :8pm 老好人卡特、中美蜜月期总设计师，究竟给了咱们哪三个硬核支持 # 吉米卡特 # 历史 # 历史人物 # 美国总统  https://v.douyin.com/BLm2ZuiFqGs/ 复制此链接，打开Dou音搜索，直接观看视频！";

        System.out.println("开始抓取视频数据...");
        try {
            DouyinVideoData result = DouyinScraper.fetchVideoData(shareText);
            if (result != null) {
                System.out.println("\n抓取成功！获取到的数据对象为：");
                System.out.println(result);
                System.out.println("-------------------------");
                System.out.println("提取的真实ID: " + result.getVideoId());
                System.out.println("作者名: " + result.getAuthorName());
                System.out.println("发布时间: " + result.getCreateTime());
                System.out.println("点赞数: " + result.getDiggCount());
                System.out.println("封面图: " + result.getCoverUrl());
                System.out.println("-------------------------");
            } else {
                System.out.println("抓取失败或未能获取到数据。");
            }
        } catch (Exception e) {
            // 在实际项目中，业务层的全局异常拦截器会自动捕获 BusinessException 并返回给前端
            System.err.println("业务异常拦截: " + e.getMessage());
        }
    }
}