package com.lingying.digitalhuman.integration.ai.spi;

import io.reactivex.Flowable;

/**
 * 大模型流式对话能力 SPI（文案创作、视频文案提取等）。
 */
public interface AiChatProvider {

    /** 厂商编码，与库表 ai_provider_code 一致（如 volc-ark）。 */
    String providerCode();

    /**
     * 流式对话，按 token 片段推送。
     *
     * @param model        方舟模型 ID
     * @param systemPrompt 系统提示词
     * @param userPrompt   用户提示词
     * @param logLabel     日志标签
     * @return 文本片段流
     */
    Flowable<String> streamChatReactive(String model, String systemPrompt, String userPrompt, String logLabel);
}
