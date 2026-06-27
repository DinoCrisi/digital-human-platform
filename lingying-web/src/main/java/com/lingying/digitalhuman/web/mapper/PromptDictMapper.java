package com.lingying.digitalhuman.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingying.digitalhuman.core.entity.PromptDict;
import org.apache.ibatis.annotations.Mapper;

/**
 * 提示词字典 Mapper
 */
@Mapper
public interface PromptDictMapper extends BaseMapper<PromptDict> {
}
