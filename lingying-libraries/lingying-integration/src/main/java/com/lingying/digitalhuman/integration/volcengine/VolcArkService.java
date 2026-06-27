package com.lingying.digitalhuman.integration.volcengine;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.volcengine.config.DoubaoProperties;
import com.lingying.digitalhuman.integration.volcengine.portable.PortableTextToImageService;
import com.volcengine.ark.runtime.exception.ArkException;
import com.volcengine.ark.runtime.model.completion.chat.*;
import com.volcengine.ark.runtime.model.content.generation.*;
import com.volcengine.ark.runtime.model.images.generation.GenerateImagesRequest;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.volcengine.ark.runtime.service.ArkService;
import io.reactivex.Flowable;
import io.reactivex.functions.Action;
import io.reactivex.functions.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ???? SDK ????????? {@link com.lingying.digitalhuman.integration.ai.facade.AiIntegrationFacade}?
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "integration.doubao", name = "api-key")
public class VolcArkService {

    private static final String CONTENT_TYPE_TEXT = "text";
    private static final String CONTENT_TYPE_IMAGE_URL = "image_url";
    private static final String ROLE_FIRST_FRAME = "first_frame";
    private static final String ROLE_LAST_FRAME = "last_frame";

    private final ArkService arkService;
    private final DoubaoProperties properties;

    // ... [????????????????????] ...

    /**
     * ?????????????????? RxJava ? Flowable????????????????
     */
    public Flowable<String> streamChatReactive(String model, String systemPrompt, String userPrompt, String logLabel) {
        if (StrUtil.isBlank(userPrompt)) {
            return Flowable.error(BusinessException.error("?????????"));
        }

        String resolvedModel = resolveChatModel(model);
        List<ChatMessage> messages = new ArrayList<>();
        if (StrUtil.isNotBlank(systemPrompt)) {
            messages.add(ChatMessage.builder()
                    .role(ChatMessageRole.SYSTEM)
                    .content(systemPrompt)
                    .build());
        }
        messages.add(ChatMessage.builder()
                .role(ChatMessageRole.USER)
                .content(userPrompt.trim())
                .build());

        ChatCompletionRequest request = ChatCompletionRequest.builder()
                .model(resolvedModel)
                .messages(messages)
                .build();

        String label = StrUtil.blankToDefault(logLabel, "????(Reactive)");
        log.info(">>>> ????{}, model={}, userPromptLength={}", label, resolvedModel, userPrompt.length());

        return arkService.streamChatCompletion(request)
                .map(this::extractDeltaContent)
                // ????? delta??????????
                .filter(StrUtil::isNotBlank);
    }

    private String resolveChatModel(String model) {
        if (StrUtil.isNotBlank(model)) {
            return model.trim();
        }
        if (StrUtil.isNotBlank(properties.getModelId())) {
            return properties.getModelId();
        }
        throw BusinessException.error("???????????? model ??? integration.doubao.model-id");
    }

    private String extractDeltaContent(ChatCompletionChunk chunk) {
        if (chunk == null || chunk.getChoices() == null || chunk.getChoices().isEmpty()) {
            return null;
        }
        ChatCompletionChoice choice = chunk.getChoices().get(0);
        if (choice == null || choice.getMessage() == null) {
            return null;
        }
        Object content = choice.getMessage().getContent();
        return content != null ? content.toString() : null;
    }

}