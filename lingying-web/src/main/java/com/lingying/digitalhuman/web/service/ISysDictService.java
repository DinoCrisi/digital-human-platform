package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.entity.SysDict;
import com.lingying.digitalhuman.core.vo.SysDictItemVo;
import com.lingying.digitalhuman.core.vo.SysDictTypeVo;

import java.util.List;

/**
 * 系统数据字典表 服务类
 */
public interface ISysDictService extends IService<SysDict> {

    /**
     * 查询已启用的字典类型列表（去重 dict_code + dict_name）
     */
    List<SysDictTypeVo> listDictTypes();

    /**
     * 按字典编码查询字典项列表（用于下拉等）
     */
    List<SysDictItemVo> listItemsByDictCode(String dictCode);
}
