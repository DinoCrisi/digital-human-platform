package com.lingying.digitalhuman.schedule.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.core.entity.AiModel;

public interface IAiModelService extends IService<AiModel> {

    String requireModelCode(Long modelId, AiModelTypeEnum expectedType);

    String requireProviderCode(Long modelId, AiModelTypeEnum expectedType);
}
