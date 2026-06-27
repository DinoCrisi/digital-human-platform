package com.lingying.digitalhuman.core.util;

import java.util.regex.Pattern;

/**
 * 训练视频 / 原声音色命名工具。
 * <p>
 * 快速创作 v2 保存训练视频时会自动追加 {@code _yyMMddHHmmss_xxxx}（4 位随机码）以保证文件名唯一，
 * 展示时仅去掉末尾 4 位随机码，保留时间戳及「原声」等其余命名。
 */
public final class TrainingAssetNameUtils {

    /**
     * 匹配 {@code _yyMMddHHmmss_xxxx} 中的末尾 4 位随机码，保留 {@code _yyMMddHHmmss}。
     */
    private static final Pattern FAST_VIDEO_RANDOM_SUFFIX =
            Pattern.compile("(_\\d{12})_[0-9a-fA-F]{4}$");

    private TrainingAssetNameUtils() {
    }

    /**
     * 去掉快速创作自动追加的末尾 4 位随机码（保留 {@code _yyMMddHHmmss}）。
     */
    public static String stripFastVideoRandomSuffix(String baseName) {
        if (baseName == null) {
            return null;
        }
        String trimmed = baseName.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        return FAST_VIDEO_RANDOM_SUFFIX.matcher(trimmed).replaceFirst("$1");
    }

    /**
     * 根据训练视频文件名生成「xxx原声」展示名（仅去掉末尾 4 位随机码）。
     */
    public static String buildOriginalVoiceName(String videoName, String fallbackBaseName) {
        String base = stripFileExtension(videoName);
        base = stripFastVideoRandomSuffix(base);
        if (base == null || base.isBlank()) {
            base = fallbackBaseName;
        }
        return base + "原声";
    }

    /**
     * 训练视频列表/详情展示：仅去掉末尾 4 位随机码（兼容历史数据）。
     */
    public static String toDisplayTrainingVideoName(String videoName) {
        if (videoName == null || videoName.isBlank()) {
            return videoName;
        }
        String ext = "";
        String base = videoName.trim();
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            ext = base.substring(dot);
            base = base.substring(0, dot);
        }
        return stripFastVideoRandomSuffix(base) + ext;
    }

    /**
     * 音色列表/详情展示：仅去掉末尾 4 位随机码（兼容历史数据）。
     */
    public static String toDisplayVoiceName(String voiceName) {
        if (voiceName == null || voiceName.isBlank()) {
            return voiceName;
        }
        if (voiceName.endsWith("原声") && voiceName.length() > 2) {
            String core = voiceName.substring(0, voiceName.length() - 2);
            core = stripFastVideoRandomSuffix(core);
            return core + "原声";
        }
        return stripFastVideoRandomSuffix(voiceName);
    }

    static String stripFileExtension(String name) {
        if (name == null || name.isBlank()) {
            return name;
        }
        String trimmed = name.trim();
        int dot = trimmed.lastIndexOf('.');
        if (dot > 0) {
            return trimmed.substring(0, dot);
        }
        return trimmed;
    }
}
