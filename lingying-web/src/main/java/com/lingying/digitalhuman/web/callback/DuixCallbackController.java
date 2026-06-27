package com.lingying.digitalhuman.web.callback;

import com.lingying.digitalhuman.core.callback.AudioCallback;
import com.lingying.digitalhuman.core.callback.VideoCallback;
import com.lingying.digitalhuman.web.service.DuixCallbackService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("duix")
public class DuixCallbackController {

    @Resource
    DuixCallbackService baseService;

    /**
     * 音频生成回调
     *
     * @param sseId 历史兼容参数（Duix 回调 URL 携带），SSE 路由以 synthesisId 对应 DB owner 为准
     * @since: 2026/5/7
     */
    @PostMapping("audio-generate-result")
    public void audioGenerateResult(
            @RequestParam(name = "sseId") String sseId,
            @RequestParam(name = "synthesisId") String synthesisId,
            @RequestBody AudioCallback callback) {
        if (callback == null) {
            callback = new AudioCallback();
        }
        callback.setSseId(sseId);
        callback.setSynthesisId(synthesisId);

        // 在这里你就可以同时使用 URL 上的 sseId 和 Body 里的 callback 对象了
        baseService.audioGenerateResult(callback);
    }

    /**
     * 视频生成回调
     *
     * @param sseId 历史兼容参数（Duix 回调 URL 携带），SSE 路由以 videoProjectId 对应 DB owner 为准
     * @since: 2026/5/7
     */
    @PostMapping("video-generate-result")
    public void videoGenerateResult(
            @RequestParam(name = "sseId") String sseId,
            @RequestParam(name = "videoProjectId") String videoProjectId,
            @RequestBody VideoCallback callback) {
        if (callback == null) {
            callback = new VideoCallback();
        }
        callback.setSseId(sseId);
        callback.setVideoId(videoProjectId);
        baseService.videoGenerateResult(callback);
    }

}