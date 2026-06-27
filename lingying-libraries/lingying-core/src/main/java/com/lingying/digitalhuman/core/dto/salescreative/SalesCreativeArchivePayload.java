package com.lingying.digitalhuman.core.dto.salescreative;

import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * OSS 冷归档包结构（schemaVersion=1）。
 */
@Getter
@Setter
public class SalesCreativeArchivePayload {
    private int schemaVersion = 1;
    private Map<String, Object> session;
    private List<Map<String, Object>> batches;
    private List<Map<String, Object>> scriptItems;
    private List<Map<String, Object>> messages;
}
