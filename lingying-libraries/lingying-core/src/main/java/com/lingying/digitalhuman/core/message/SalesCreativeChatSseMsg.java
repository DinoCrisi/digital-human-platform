package com.lingying.digitalhuman.core.message;

import com.lingying.digitalhuman.core.dto.salescreative.SalesCreativeMessageVo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "销售创作台聊天 SSE 消息")
public class SalesCreativeChatSseMsg {

    @Schema(description = "阶段：meta-元信息 delta-流式片段 complete-完成 error-失败")
    private String phase;

    @Schema(description = "流式文本片段（phase=delta）")
    private String delta;

    @Schema(description = "会话 ID（phase=meta|complete）")
    private String sessionId;

    @Schema(description = "意图 consult|generate|modify（phase=meta|complete）")
    private String intent;

    @Schema(description = "完整消息时间线（phase=complete）")
    private List<SalesCreativeMessageVo> messages;

    @Schema(description = "本轮回复摘要（phase=complete）")
    private SalesCreativeMessageVo reply;

    @Schema(description = "改稿正文（phase=complete，intent=modify）")
    private String modifiedScript;

    @Schema(description = "错误信息（phase=error）")
    private String errorMessage;

    public static SalesCreativeChatSseMsg meta(String sessionId, String intent) {
        SalesCreativeChatSseMsg msg = new SalesCreativeChatSseMsg();
        msg.setPhase("meta");
        msg.setSessionId(sessionId);
        msg.setIntent(intent);
        return msg;
    }

    public static SalesCreativeChatSseMsg delta(String text) {
        SalesCreativeChatSseMsg msg = new SalesCreativeChatSseMsg();
        msg.setPhase("delta");
        msg.setDelta(text);
        return msg;
    }

    public static SalesCreativeChatSseMsg complete(
            String sessionId,
            String intent,
            List<SalesCreativeMessageVo> messages,
            SalesCreativeMessageVo reply,
            String modifiedScript) {
        SalesCreativeChatSseMsg msg = new SalesCreativeChatSseMsg();
        msg.setPhase("complete");
        msg.setSessionId(sessionId);
        msg.setIntent(intent);
        msg.setMessages(messages);
        msg.setReply(reply);
        msg.setModifiedScript(modifiedScript);
        return msg;
    }

    public static SalesCreativeChatSseMsg error(String errorMessage) {
        SalesCreativeChatSseMsg msg = new SalesCreativeChatSseMsg();
        msg.setPhase("error");
        msg.setErrorMessage(errorMessage);
        return msg;
    }
}
