package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.core.dto.PromptDictQueryDto;
import com.lingying.digitalhuman.core.vo.PromptDictOptionVo;
import com.lingying.digitalhuman.web.service.IPromptDictService;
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
 * 提示词字典
 */
@Tag(name = "提示词字典", description = "情感基调、图片风格等提示词配置")
@Validated
@RestController
@RequestMapping("/web/promptDict")
public class PromptDictController {

    @Resource
    private IPromptDictService promptDictService;

    @Operation(summary = "按类型查询字典列表", description = "dictType：1-情感基调（常规视频创作） 2-图片风格（文生图） 3-语调（常规视频创作） 4-行业（AI文案生成） 5-场景（AI文案生成） 6-语气风格（AI文案生成）")
    @PostMapping("list")
    public List<PromptDictOptionVo> list(@Valid @RequestBody PromptDictQueryDto query) {
        return promptDictService.listOptions(query.getDictType());
    }
}
