package com.lingying.digitalhuman.schedule.salescreative.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 口播听写语义分段（字粒度不可用时的 fallback）。
 */
@Getter
@Setter
public class SalesBrollSpeechSegment {

    private String text;

    private double startSec;

    private double endSec;
}
