package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.core.entity.AiModel;
import com.lingying.digitalhuman.core.vo.AiModelOptionVo;

import java.util.List;

/**
 * AI 模型配置服务
 */
public interface IAiModelService extends IService<AiModel> {

    List<AiModelOptionVo> listOptions(Integer modelType);

    /**
     * 校验模型可用并返回火山方舟 model（model_code）
     */
    String requireModelCode(Long modelId, AiModelTypeEnum expectedType);

    /**
     * 校验模型可用并返回 AI 厂商编码（provider_code）
     */
    String requireProviderCode(Long modelId, AiModelTypeEnum expectedType);
}
