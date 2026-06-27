package com.lingying.digitalhuman.integration.utils;

import com.lingying.digitalhuman.common.exception.BusinessException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Iterator;

/**
 * 火山 Ark CreateAsset 参考图尺寸校验（宽高均须在 300–6000 像素）。
 */
public final class ReferenceImageDimensionValidator {

    public static final int MIN_PX = 300;
    public static final int MAX_PX = 6000;

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 15_000;

    private ReferenceImageDimensionValidator() {
    }

    public static void validateUrl(String imageUrl, String label) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw BusinessException.error(label + "不能为空");
        }
        Dimension dimension = readDimension(imageUrl.trim());
        assertInRange(label, dimension.width(), dimension.height());
    }

    private static void assertInRange(String label, int width, int height) {
        if (width < MIN_PX || width > MAX_PX || height < MIN_PX || height > MAX_PX) {
            throw BusinessException.error(String.format(
                    "%s尺寸不符合要求：宽高均须在 %d–%d 像素之间（当前宽=%d，高=%d）",
                    label, MIN_PX, MAX_PX, width, height));
        }
    }

    private static Dimension readDimension(String imageUrl) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(imageUrl).toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw BusinessException.error("无法读取" + abbreviateUrl(imageUrl) + "：HTTP " + code);
            }
            try (InputStream inputStream = conn.getInputStream();
                 ImageInputStream imageInputStream = ImageIO.createImageInputStream(inputStream)) {
                if (imageInputStream == null) {
                    throw BusinessException.error("无法读取图片尺寸，请确认图片地址可访问且为 JPG/PNG 等常见格式");
                }
                Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInputStream);
                if (!readers.hasNext()) {
                    throw BusinessException.error("无法识别图片格式，请上传 JPG/PNG 等常见格式");
                }
                ImageReader reader = readers.next();
                try {
                    reader.setInput(imageInputStream, true, true);
                    return new Dimension(reader.getWidth(0), reader.getHeight(0));
                } finally {
                    reader.dispose();
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw BusinessException.error("无法读取图片尺寸：" + abbreviateUrl(imageUrl));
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

    private record Dimension(int width, int height) {
    }
}
