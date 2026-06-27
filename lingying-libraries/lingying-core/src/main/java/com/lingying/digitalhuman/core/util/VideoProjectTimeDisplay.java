package com.lingying.digitalhuman.core.util;

/**
 * 视频项目时长展示默认值，与 {@link com.lingying.digitalhuman.core.vo.VideoProjectVo} 保持一致。
 */
public final class VideoProjectTimeDisplay {

    /** 无预估时长时的默认展示值（秒），与接口列表一致：60 * 3 */
    public static final long DEFAULT_GENERATOR_TOTAL_SECONDS = 60L * 3;

    private VideoProjectTimeDisplay() {
    }

    public static Long resolveGeneratorTotalSeconds(Long seconds) {
        return seconds != null ? seconds : DEFAULT_GENERATOR_TOTAL_SECONDS;
    }
}
