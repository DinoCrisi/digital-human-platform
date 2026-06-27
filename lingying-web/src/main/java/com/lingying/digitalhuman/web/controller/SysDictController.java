package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.core.dto.SysDictQueryDto;
import com.lingying.digitalhuman.core.vo.SysDictItemVo;
import com.lingying.digitalhuman.core.vo.SysDictTypeVo;
import com.lingying.digitalhuman.web.service.ISysDictService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统数据字典
 */
@Tag(name = "系统字典", description = "t_sys_dict 通用字典：年龄范围、职业类型等")
@Validated
@RestController
@RequestMapping("/web/sysDict")
public class SysDictController {

    @Resource
    private ISysDictService sysDictService;

    @Operation(summary = "字典类型列表", description = "返回所有已启用的字典编码与名称，如 age_range（年龄范围）、profession（职业类型）")
    @PostMapping("types")
    public List<SysDictTypeVo> types() {
        return sysDictService.listDictTypes();
    }

    @Operation(summary = "按编码查询字典项", description = "传入 dictCode，返回该类型下全部选项（itemValue / itemText）")
    @PostMapping("list")
    public List<SysDictItemVo> list(@Valid @RequestBody SysDictQueryDto query) {
        return sysDictService.listItemsByDictCode(query.getDictCode());
    }
}
