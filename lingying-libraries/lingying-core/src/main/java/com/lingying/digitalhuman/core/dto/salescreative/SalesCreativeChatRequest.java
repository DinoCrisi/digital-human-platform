package com.lingying.digitalhuman.core.dto.salescreative;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SalesCreativeChatRequest {
    private String sessionId;

    @NotBlank(message = "消息内容不能为空")
    private String message;

    private QuotedScript quotedScript;

    @Getter
    @Setter
    public static class QuotedScript {
        private String id;
        private String title;
        private String content;
        private String type;
    }
}
