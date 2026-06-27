package com.lingying.digitalhuman.core.dto.salescreative;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

@Getter
@Setter
public class SalesCreativeSessionViewVo {
    private String sessionId;
    /** 当前会话业务日期 yyyy-MM-dd */
    private String bizDate;
    /** 是否存在更早一天含内容的会话 */
    private Boolean hasPreviousDay;
    private String archiveStatus;
    private Boolean readOnly;
    private Map<String, String> params;
    private Map<String, List<String>> options;
    private List<SalesCreativeMessageVo> messages;
}
