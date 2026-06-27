package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.core.dto.AiModelQueryDto;
import com.lingying.digitalhuman.core.vo.AiModelOptionVo;
import com.lingying.digitalhuman.web.service.IAiModelService;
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
 * AI 模型配置
 */
@Tag(name = "AI模型", description = "可用模型列表查询")
@Validated
@RestController
@RequestMapping("/web/aiModel")
public class AiModelController {

    @Resource
    private IAiModelService aiModelService;

    @Operation(summary = "查询可用模型列表", description = "按类型返回模型 id、名称，model_code 由后端在调用火山时使用")
    @PostMapping("list")
    public List<AiModelOptionVo> list(@Valid @RequestBody AiModelQueryDto query) {
        return aiModelService.listOptions(query.getModelType());
    }
}
