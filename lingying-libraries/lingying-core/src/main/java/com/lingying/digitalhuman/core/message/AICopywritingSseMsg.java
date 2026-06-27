package com.lingying.digitalhuman.core.message;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 文案创作 SSE 推送载荷（事件名为任务 taskId）。
 */
@Data
@Schema(description = "文案创作 SSE 消息")
public class AICopywritingSseMsg {

    @Schema(description = "阶段：delta-流式片段 complete-完成 error-失败")
    private String phase;

    @Schema(description = "流式文本片段（phase=delta）")
    private String delta;

    @Schema(description = "拆分后的文案列表（phase=complete）")
    private List<String> copywritings;

    @Schema(description = "错误信息（phase=error）")
    private String errorMessage;

    public static AICopywritingSseMsg delta(String text) {
        AICopywritingSseMsg msg = new AICopywritingSseMsg();
        msg.setPhase("delta");
        msg.setDelta(text);
        return msg;
    }

    public static AICopywritingSseMsg complete(List<String> copywritings) {
        AICopywritingSseMsg msg = new AICopywritingSseMsg();
        msg.setPhase("complete");
        msg.setCopywritings(copywritings);
        return msg;
    }

    public static AICopywritingSseMsg error(String errorMessage) {
        AICopywritingSseMsg msg = new AICopywritingSseMsg();
        msg.setPhase("error");
        msg.setErrorMessage(errorMessage);
        return msg;
    }
}
