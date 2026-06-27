package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.core.entity.PromptDict;
import com.lingying.digitalhuman.core.vo.PromptDictOptionVo;
import com.lingying.digitalhuman.web.mapper.PromptDictMapper;
import com.lingying.digitalhuman.web.service.IPromptDictService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 提示词字典服务实现
 */
@Service
public class PromptDictServiceImpl extends ServiceImpl<PromptDictMapper, PromptDict> implements IPromptDictService {

    @Override
    public List<PromptDictOptionVo> listOptions(Integer dictType) {
        PromptDictTypeEnum typeEnum = parseDictType(dictType);
        List<PromptDict> dicts = this.list(new LambdaQueryWrapper<PromptDict>()
                .eq(PromptDict::getDictType, typeEnum.getCode())
                .eq(PromptDict::getIsDeleted, 0)
                .orderByAsc(PromptDict::getOrderId)
                .orderByAsc(PromptDict::getId)
        );
        return dicts.stream().map(dict -> {
            PromptDictOptionVo vo = new PromptDictOptionVo();
            vo.setId(dict.getId());
            vo.setDictName(dict.getDictName());
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public String requirePromptValue(Long dictId, PromptDictTypeEnum expectedType) {
        if (dictId == null) {
            throw BusinessException.error(expectedType.getLabel() + "ID不能为空");
        }
        PromptDict dict = this.getOne(new LambdaQueryWrapper<PromptDict>()
                .eq(PromptDict::getId, dictId)
                .eq(PromptDict::getIsDeleted, 0)
        );
        if (dict == null) {
            throw BusinessException.error(expectedType.getLabel() + "不存在或已停用");
        }
        if (dict.getDictType() == null || dict.getDictType() != expectedType.getCode()) {
            throw BusinessException.error("字典类型不匹配，请选择" + expectedType.getLabel());
        }
        String promptValue = dict.getPromptValue();
        if (StrUtil.isBlank(promptValue)) {
            if (StrUtil.isBlank(dict.getDictName())) {
                throw BusinessException.error(expectedType.getLabel() + "配置无效，缺少提示词文本");
            }
            return dict.getDictName().trim();
        }
        return promptValue.trim();
    }

    private PromptDictTypeEnum parseDictType(Integer dictType) {
        try {
            return PromptDictTypeEnum.fromCode(dictType);
        } catch (IllegalArgumentException e) {
            throw BusinessException.error(e.getMessage());
        }
    }
}
