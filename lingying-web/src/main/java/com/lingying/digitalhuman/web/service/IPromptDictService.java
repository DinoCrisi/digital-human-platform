package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.common.enums.PromptDictTypeEnum;
import com.lingying.digitalhuman.core.entity.PromptDict;
import com.lingying.digitalhuman.core.vo.PromptDictOptionVo;

import java.util.List;

/**
 * 提示词字典服务
 */
public interface IPromptDictService extends IService<PromptDict> {

    List<PromptDictOptionVo> listOptions(Integer dictType);

    /**
     * 校验字典可用并返回提示词文本
     */
    String requirePromptValue(Long dictId, PromptDictTypeEnum expectedType);
}
