package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.dto.AudioSynthesisFastDto;
import com.lingying.digitalhuman.core.entity.AudioSynthesis;

public interface IAudioSynthesisService extends IService<AudioSynthesis> {
    /**
     * 提交预合成音频任务
     */
    Long submitSynthesisTask(AudioSynthesisFastDto info);
}