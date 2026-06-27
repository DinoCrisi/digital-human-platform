package com.lingying.digitalhuman.integration.volcengine.portable;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageRequest;
import com.lingying.digitalhuman.integration.ai.dto.TextToImageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 文生图便携封装（HTTP Bearer 调 {@code /images/generations}，不依赖 Ark SDK）。
 */
public class PortableTextToImageService {

    /** Seedream 5.0 等：方舟返回 InvalidParameter 时要求 width x height >= 此值（1920x1920） */
    public static final long MIN_IMAGE_PIXELS = 3_686_400L;
    private static final String FALLBACK_MIN_SIZE = "1920x1920";

    private static final Logger log = LoggerFactory.getLogger(PortableTextToImageService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final PortableRealPersonVideoConfig config;

    public PortableTextToImageService(PortableRealPersonVideoConfig config) {
        this.config = config;
    }

    public TextToImageResult generate(TextToImageRequest request) {
        if (request == null || StrUtil.isBlank(request.getPrompt())) {
            throw BusinessException.error("文生图提示词不能为空");
        }
        String model = requireModel(request.getModel());
        String bearer = config.getSeedance2BearerToken().trim();
        if (StrUtil.isBlank(bearer)) {
            throw BusinessException.error("portable bearer-token 未配置");
        }

        try {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("model", model);
            body.put("prompt", request.getPrompt().trim());
            String size = normalizeImageSize(
                    StrUtil.blankToDefault(request.getSize(), config.getDefaultImageSize()));
            body.put("size", size);
            body.put("response_format", StrUtil.blankToDefault(
                    request.getResponseFormat(), config.getDefaultImageResponseFormat()));
            body.put("stream", false);
            if (request.getSeed() != null) {
                body.put("seed", request.getSeed());
            }
            if (request.getGuidanceScale() != null) {
                body.put("guidance_scale", request.getGuidanceScale());
            }
            if (request.getWatermark() != null) {
                body.put("watermark", request.getWatermark());
            }

            String endpoint = trimTrailingSlash(config.getSeedance2BaseUrl()) + "/images/generations";
            log.info("PortableTextToImage: POST {}, model={}, size={}", endpoint, model, size);
            String raw = PortableArkHttpSupport.postJsonBearer(
                    endpoint,
                    MAPPER.writeValueAsString(body),
                    bearer,
                    config.getSeedance2ConnectTimeoutMs(),
                    config.getImageReadTimeoutMs());
            return parseResult(raw, model);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Portable 文生图异常", e);
            throw BusinessException.error("文生图失败: " + e.getMessage());
        }
    }

    private TextToImageResult parseResult(String raw, String model) throws Exception {
        JsonNode root = MAPPER.readTree(raw);
        JsonNode error = root.path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            throw BusinessException.error("文生图失败: " + error.path("message").asText(error.toString()));
        }
        JsonNode data = root.path("data");
        if (!data.isArray() || data.isEmpty()) {
            throw BusinessException.error("文生图未返回任何图片");
        }
        List<TextToImageResult.GeneratedImage> images = new ArrayList<>();
        for (JsonNode item : data) {
            images.add(TextToImageResult.GeneratedImage.builder()
                    .url(item.path("url").asText(null))
                    .b64Json(item.path("b64_json").asText(null))
                    .size(item.path("size").asText(null))
                    .build());
        }
        return TextToImageResult.builder()
                .model(StrUtil.blankToDefault(root.path("model").asText(null), model))
                .created(root.path("created").isInt() ? root.path("created").asInt() : null)
                .images(images)
                .build();
    }

    /**
     * 若传入 WxH 且总像素低于方舟下限，则按原比例放大至满足下限，避免 400 InvalidParameter。
     */
    public static String normalizeImageSize(String size) {
        if (StrUtil.isBlank(size)) {
            return FALLBACK_MIN_SIZE;
        }
        String trimmed = size.trim();
        int x = trimmed.toLowerCase().indexOf('x');
        if (x <= 0 || x >= trimmed.length() - 1) {
            return trimmed;
        }
        try {
            long w = Long.parseLong(trimmed.substring(0, x).trim());
            long h = Long.parseLong(trimmed.substring(x + 1).trim());
            if (w <= 0 || h <= 0) {
                return trimmed;
            }
            if (w * h >= MIN_IMAGE_PIXELS) {
                return trimmed;
            }
            double scale = Math.sqrt((double) MIN_IMAGE_PIXELS / (w * h));
            long newW = Math.max(1, Math.round(w * scale));
            long newH = Math.max(1, Math.round(h * scale));
            while (newW * newH < MIN_IMAGE_PIXELS) {
                newW++;
                newH = Math.max(1, Math.round((double) newW * h / w));
            }
            String scaled = newW + "x" + newH;
            log.warn("文生图 size={} 总像素低于方舟下限 {}，已同比例放大为 {}", trimmed, MIN_IMAGE_PIXELS, scaled);
            return scaled;
        } catch (NumberFormatException ignored) {
            return trimmed;
        }
    }

    private static String requireModel(String model) {
        if (StrUtil.isBlank(model)) {
            throw BusinessException.error("文生图模型不能为空");
        }
        return model.trim();
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        String value = url.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
