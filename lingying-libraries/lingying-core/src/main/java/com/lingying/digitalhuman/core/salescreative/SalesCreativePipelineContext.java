package com.lingying.digitalhuman.core.salescreative;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * t_video_project.pipeline_context JSON 结构（销售创作台编排状态）。
 */
@Data
public class SalesCreativePipelineContext {

    public static final int VERSION = 1;

    public static final String STAGE_INIT = "INIT";
    public static final String STAGE_PROCESSING = "PROCESSING";
    public static final String STAGE_WAIT_MAIN_VIDEO = "WAIT_MAIN_VIDEO";
    public static final String STAGE_WAIT_BROLL = "WAIT_BROLL";
    public static final String STAGE_COMPOSING = "COMPOSING";
    public static final String STAGE_DONE = "DONE";
    public static final String STAGE_FAILED = "FAILED";

    private int version = VERSION;

    private String sseId;

    private String stage = STAGE_INIT;

    private Integer timelineFps = 30;

    private boolean brollReady;

    private boolean mainVideoReady;

    /** 口播 Duix 成片 URL（合成前中间态，非最终 video_url） */
    private String mainVideoUrl;

    private List<SalesCreativeBrollInsert> brollInserts = new ArrayList<>();

    private Long digitalHumanId;

    @Data
    public static class SalesCreativeBrollInsert {

        private String shotId;

        private String brollVideoUrl;

        private Integer insertStartFrame;

        private Integer insertEndFrame;

        private String scriptAnchor;
    }
}
