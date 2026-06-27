package com.lingying.digitalhuman.schedule.salescreative.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollSeedance2Properties;
import com.lingying.digitalhuman.schedule.salescreative.dto.BrollVideoGenerateItem;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollGenerateRequest;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollGenerateResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 销售创作台：口播文案 → 空镜规划 JSON → Seedance2 文生视频 →（可选）FFmpeg 合成。
 */
@Slf4j
@Service
public class SalesBrollService {

    @Resource
    private SalesBrollLlmService brollLlmService;

    @Resource
    private SalesBrollSeedanceVideoService brollSeedanceVideoService;

    @Resource
    private SalesBrollSeedance2Properties seedance2Properties;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public SalesBrollGenerateResult planAndGenerate(SalesBrollGenerateRequest request) {
        log.info("========== [销售创作台·空镜] 开始处理，文案长度={} ==========",
                request.getScriptText() == null ? 0 : request.getScriptText().length());

        JsonNode plan = brollLlmService.planBrollFromScript(request.getScriptText());

        List<BrollVideoGenerateItem> videos = brollSeedanceVideoService.generateBrollVideos(plan);

        SalesBrollGenerateResult result = new SalesBrollGenerateResult();
        result.setPlan(plan);
        try {
            result.setPlanJson(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(plan));
        } catch (Exception e) {
            result.setPlanJson(plan.toString());
        }
        result.setGeneratedVideos(videos);
        result.setSeedance2Configured(seedance2Properties.isConfigured());
        if (seedance2Properties.isConfigured()) {
            result.setMessage("已完成空镜规划与 Seedance 文生视频");
        } else {
            result.setMessage("已完成空镜规划；Seedance2.0 未配置，生视频结果为 stub（请查看终端/控制台 JSON 与 videoPrompt）");
        }

        log.info("========== [销售创作台·空镜] 处理结束 seedance2Configured={} brollCount={} ==========",
                result.isSeedance2Configured(), videos.size());
        return result;
    }
}
