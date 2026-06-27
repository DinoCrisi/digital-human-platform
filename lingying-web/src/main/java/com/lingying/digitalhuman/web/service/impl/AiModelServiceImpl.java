package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.enums.AiModelTypeEnum;
import com.lingying.digitalhuman.common.enums.AiProviderCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.AiModel;
import com.lingying.digitalhuman.core.vo.AiModelOptionVo;
import com.lingying.digitalhuman.web.mapper.AiModelMapper;
import com.lingying.digitalhuman.web.service.IAiModelService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * AI 模型配置服务实现
 */
@Service
public class AiModelServiceImpl extends ServiceImpl<AiModelMapper, AiModel> implements IAiModelService {

    @Override
    public List<AiModelOptionVo> listOptions(Integer modelType) {
        AiModelTypeEnum typeEnum;
        try {
            typeEnum = AiModelTypeEnum.fromCode(modelType);
        } catch (IllegalArgumentException e) {
            throw BusinessException.error(e.getMessage());
        }
        List<AiModel> models = this.list(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getModelType, typeEnum.getCode())
                .eq(AiModel::getIsDeleted, 0)
                .orderByAsc(AiModel::getId)
        );
        return models.stream().map(model -> {
            AiModelOptionVo vo = new AiModelOptionVo();
            vo.setId(model.getId());
            vo.setModelName(model.getModelName());
            vo.setRemark(model.getRemark());
            return vo;
        }).collect(Collectors.toList());
    }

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
                .eq(AiModel::getIsDeleted, 0)
        );
        if (model == null) {
            throw BusinessException.error("模型不存在或已停用");
        }
        if (model.getModelType() == null || model.getModelType() != expectedType.getCode()) {
            throw BusinessException.error("模型类型不匹配，请选择" + expectedType.getLabel());
        }
        if (StrUtil.isBlank(model.getModelCode())) {
            throw BusinessException.error("模型配置无效，缺少 model_code");
        }
        return model;
    }
}
