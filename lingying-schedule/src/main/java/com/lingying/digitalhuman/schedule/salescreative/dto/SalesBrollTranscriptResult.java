package com.lingying.digitalhuman.schedule.salescreative.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 豆包对口播视频的听写结果。
 */
@Getter
@Setter
public class SalesBrollTranscriptResult {

    /** 听写全文（校正后） */
    private String fullText;

    /** 字/词级时间戳（首选对齐依据） */
    private List<SalesBrollWordTimestamp> words = new ArrayList<>();

    /** 语义分段（fallback） */
    private List<SalesBrollSpeechSegment> segments = new ArrayList<>();

    public boolean hasWords() {
        return words != null && !words.isEmpty();
    }

    public boolean hasSegments() {
        return segments != null && !segments.isEmpty();
    }
}
