package com.lingying.digitalhuman.common.constants;

/**
 * AI 文案创作：多条方案之间的分隔符（须与提示词中约定一致）。
 */
public final class CopywritingConstants {

    /**
     * 火山模型输出多条文案时使用的分隔符，独占一行。
     */
    public static final String OPTION_SEPARATOR = "\n<<<LINGYING_COPY_OPTION>>>\n";

    public static final int MIN_GENERATE_COUNT = 1;
    public static final int MAX_GENERATE_COUNT = 10;
    public static final int DEFAULT_GENERATE_COUNT = 3;

    private CopywritingConstants() {
    }
}
