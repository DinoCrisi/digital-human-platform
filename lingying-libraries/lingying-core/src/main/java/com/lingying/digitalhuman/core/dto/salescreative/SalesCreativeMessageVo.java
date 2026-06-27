package com.lingying.digitalhuman.core.dto.salescreative;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

@Getter
@Setter
public class SalesCreativeMessageVo {
    private String id;
    private String role;
    private String section;
    private String kind;
    private String content;
    private String intent;
    private String timestamp;
    private Map<String, Object> script;
}
