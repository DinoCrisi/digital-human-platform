package com.lingying.digitalhuman.integration.ai.volc;

import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.integration.ai.spi.AiChatProvider;
import com.lingying.digitalhuman.integration.volcengine.VolcArkService;
import io.reactivex.Flowable;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

/**
 * 火山方舟流式对话适配器。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnBean(VolcArkService.class)
public class VolcArkChatAdapter implements AiChatProvider {

    private final VolcArkService volcArkService;

    @Override
    public String providerCode() {
        return AiProviderCodeEnum.VOLC_ARK.getCode();
    }

    @Override
    public Flowable<String> streamChatReactive(String model, String systemPrompt, String userPrompt, String logLabel) {
        return volcArkService.streamChatReactive(model, systemPrompt, userPrompt, logLabel);
    }
}
