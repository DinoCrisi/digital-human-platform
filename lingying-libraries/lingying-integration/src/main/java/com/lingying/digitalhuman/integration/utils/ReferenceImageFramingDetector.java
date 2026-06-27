package com.lingying.digitalhuman.integration.utils;

import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;

/**
 * 根据参考图画面内容估算人物景别（全身 / 半身 / 近景），用于图生视频提示词。
 * <p>
 * 基于前景像素垂直占位与底部留白启发式，不依赖第三方 CV 服务。
 */
@Slf4j
public final class ReferenceImageFramingDetector {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;
    private static final int MAX_EDGE_PX = 480;

    private ReferenceImageFramingDetector() {
    }

    /**
     * 从公网可访问的图片 URL 检测景别；失败时返回 {@link ReferenceImageFraming#MATCH_REFERENCE}。
     */
    public static ReferenceImageFraming detect(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return ReferenceImageFraming.MATCH_REFERENCE;
        }
        try {
            BufferedImage scaled = loadScaled(imageUrl.trim(), MAX_EDGE_PX);
            if (scaled == null) {
                return ReferenceImageFraming.MATCH_REFERENCE;
            }
            return detectFromImage(scaled);
        } catch (Exception e) {
            log.warn("参考图景别检测失败，将使用「跟随参考图」提示词: {}", abbreviateUrl(imageUrl), e);
            return ReferenceImageFraming.MATCH_REFERENCE;
        }
    }

    static ReferenceImageFraming detectFromImage(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (width < 10 || height < 10) {
            return ReferenceImageFraming.MATCH_REFERENCE;
        }

        int top = height;
        int bottom = 0;
        int foregroundCount = 0;
        int threshold = Math.max(80, width * height / 200);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (isForegroundPixel(image.getRGB(x, y))) {
                    foregroundCount++;
                    if (y < top) {
                        top = y;
                    }
                    if (y > bottom) {
                        bottom = y;
                    }
                }
            }
        }

        if (foregroundCount < threshold || bottom <= top) {
            return ReferenceImageFraming.MATCH_REFERENCE;
        }

        double verticalCoverage = (bottom - top + 1.0) / height;
        double bottomMargin = (height - 1 - bottom) / (double) height;
        double topMargin = top / (double) height;

        // 人物占满高度且脚底贴近画幅下缘 → 全身
        if (verticalCoverage >= 0.68 && bottomMargin <= 0.14 && topMargin <= 0.22) {
            return ReferenceImageFraming.FULL_BODY;
        }
        // 人物高度中等、下缘不在底部 → 半身
        if (verticalCoverage >= 0.38 && verticalCoverage < 0.78) {
            return ReferenceImageFraming.HALF_BODY;
        }
        // 人物仅占画面上部 → 近景
        if (verticalCoverage < 0.42 && bottomMargin >= 0.25) {
            return ReferenceImageFraming.HEADSHOT;
        }
        return ReferenceImageFraming.MATCH_REFERENCE;
    }

    private static boolean isForegroundPixel(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int brightness = (r + g + b) / 3;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int saturation = max - min;
        if (brightness >= 248 && saturation <= 18) {
            return false;
        }
        if (g > r * 1.15 && g > b * 1.15 && brightness > 80) {
            return false;
        }
        return brightness < 245 && saturation > 12;
    }

    private static BufferedImage loadScaled(String imageUrl, int maxEdge) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(imageUrl).toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            try (InputStream in = conn.getInputStream()) {
                BufferedImage original = ImageIO.read(in);
                if (original == null) {
                    return null;
                }
                int w = original.getWidth();
                int h = original.getHeight();
                int longest = Math.max(w, h);
                if (longest <= maxEdge) {
                    return original;
                }
                double scale = maxEdge / (double) longest;
                int nw = Math.max(1, (int) Math.round(w * scale));
                int nh = Math.max(1, (int) Math.round(h * scale));
                Image scaled = original.getScaledInstance(nw, nh, Image.SCALE_SMOOTH);
                BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = out.createGraphics();
                g.drawImage(scaled, 0, 0, null);
                g.dispose();
                return out;
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String abbreviateUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        if (trimmed.length() <= 80) {
            return trimmed;
        }
        return trimmed.substring(0, 40) + "..." + trimmed.substring(trimmed.length() - 30);
    }
}
