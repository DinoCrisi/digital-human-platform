package com.lingying.digitalhuman.core.dto.salescreative;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class SalesCreativeDayHistoryVo {
    /** 业务日期 yyyy-MM-dd */
    private String bizDate;
    private String sessionId;
    /** 是否还有更早一天含内容的会话 */
    private Boolean hasMore;
    /** 当日完整消息（推荐 + 聊天） */
    private List<SalesCreativeMessageVo> messages;
}
