package com.lingying.digitalhuman.web.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lingying.digitalhuman.core.entity.SysDict;
import com.lingying.digitalhuman.core.vo.SysDictItemVo;
import com.lingying.digitalhuman.core.vo.SysDictTypeVo;
import com.lingying.digitalhuman.web.mapper.SysDictMapper;
import com.lingying.digitalhuman.web.service.ISysDictService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统数据字典表 服务实现类
 */
@Service
public class SysDictServiceImpl extends ServiceImpl<SysDictMapper, SysDict> implements ISysDictService {

    @Override
    public List<SysDictTypeVo> listDictTypes() {
        List<SysDict> rows = this.list(new LambdaQueryWrapper<SysDict>()
                .select(SysDict::getDictCode, SysDict::getDictName)
                .eq(SysDict::getIsDeleted, false)
                .eq(SysDict::getStatus, true)
                .orderByAsc(SysDict::getDictCode)
                .orderByAsc(SysDict::getSortOrder)
                .orderByAsc(SysDict::getId));

        Map<String, SysDictTypeVo> distinct = new LinkedHashMap<>();
        for (SysDict row : rows) {
            if (StrUtil.isBlank(row.getDictCode())) {
                continue;
            }
            distinct.putIfAbsent(row.getDictCode(), toTypeVo(row));
        }
        return new ArrayList<>(distinct.values());
    }

    @Override
    public List<SysDictItemVo> listItemsByDictCode(String dictCode) {
        String code = dictCode == null ? null : dictCode.trim();
        List<SysDict> rows = this.list(new LambdaQueryWrapper<SysDict>()
                .eq(SysDict::getDictCode, code)
                .eq(SysDict::getIsDeleted, false)
                .eq(SysDict::getStatus, true)
                .orderByAsc(SysDict::getSortOrder)
                .orderByAsc(SysDict::getId));
        return rows.stream().map(this::toItemVo).toList();
    }

    private SysDictTypeVo toTypeVo(SysDict row) {
        SysDictTypeVo vo = new SysDictTypeVo();
        vo.setDictCode(row.getDictCode());
        vo.setDictName(row.getDictName());
        return vo;
    }

    private SysDictItemVo toItemVo(SysDict row) {
        SysDictItemVo vo = new SysDictItemVo();
        vo.setId(row.getId());
        vo.setDictCode(row.getDictCode());
        vo.setDictName(row.getDictName());
        vo.setItemValue(row.getItemValue());
        vo.setItemText(row.getItemText());
        vo.setSortOrder(row.getSortOrder());
        vo.setIsDefault(row.getIsDefault());
        return vo;
    }
}
