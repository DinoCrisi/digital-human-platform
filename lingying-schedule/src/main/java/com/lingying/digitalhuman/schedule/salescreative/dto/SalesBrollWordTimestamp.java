package com.lingying.digitalhuman.schedule.salescreative.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 口播听写字/词级时间戳。
 */
@Getter
@Setter
public class SalesBrollWordTimestamp {

    /** 字或词文本 */
    private String text;

    /** 在口播音频中的起始秒 */
    private double startSec;

    /** 在口播音频中的结束秒 */
    private double endSec;
}
