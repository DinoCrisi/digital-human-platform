package com.lingying.digitalhuman.schedule.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AiModel;
import com.lingying.digitalhuman.schedule.mapper.AiModelMapper;
import com.lingying.digitalhuman.schedule.service.IAiModelService;
import org.springframework.stereotype.Service;

@Service
public class AiModelServiceImpl extends ServiceImpl<AiModelMapper, AiModel> implements IAiModelService {

    @Override
    public String requireModelCode(Long modelId, AiModelTypeEnum expectedType) {
        return requireModel(modelId, expectedType).getModelCode().trim();
    }

    @Override
    public String requireProviderCode(Long modelId, AiModelTypeEnum expectedType) {
        AiModel model = requireModel(modelId, expectedType);
        if (StrUtil.isBlank(model.getProviderCode())) {
            return AiProviderCodeEnum.defaultProvider().getCode();
        }
        return AiProviderCodeEnum.fromCode(model.getProviderCode()).getCode();
    }

    private AiModel requireModel(Long modelId, AiModelTypeEnum expectedType) {
        if (modelId == null) {
            throw BusinessException.error("模型ID不能为空");
        }
        AiModel model = this.getOne(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getId, modelId)
                .eq(AiModel::getIsDeleted, 0));
        if (model == null) {
            throw BusinessException.error("模型不存在或已停用");
        }
        if (model.getModelType() == null || model.getModelType() != expectedType.getCode()) {
            throw BusinessException.error("模型类型不匹配，请选择" + expectedType.getLabel());
        }
        if (StrUtil.isBlank(model.getModelCode())) {
            throw BusinessException.error("模型 code 未配置");
        }
        return model;
    }
}
