package com.lingying.digitalhuman.web.controller;

import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.core.dto.AICopywritingCreationDto;
import com.lingying.digitalhuman.core.dto.AssetImgTaskDto;
import com.lingying.digitalhuman.core.dto.DouyingCrawlDataDto;
import com.lingying.digitalhuman.core.dto.TextGenImageDto;
import com.lingying.digitalhuman.core.vo.AssetImgTaskVo;
import com.lingying.digitalhuman.core.vo.AssetsCountVo;
import com.lingying.digitalhuman.core.vo.DouyinVideoData;
import com.lingying.digitalhuman.tmpfeaturelimit.ConsumeMode;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimit;
import com.lingying.digitalhuman.web.service.CommonService;
import com.lingying.digitalhuman.common.enums.TmpFeatureCodeEnum;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 通用接口
 * @since: 2026/5/8
 */
@Tag(name = "通用接口", description = "提供基础数据统计、公共配置等通用功能")
@Validated
@RequestMapping("common")
@RestController
public class CommonController {

    @Resource
    CommonService baseService;

    /**
     * 资产统计
     * @since: 2026/5/8
     */
    @Operation(summary = "资产统计", description = "统计当前系统中各类数字人资产的总量及分类数据")
    @PostMapping("assetCount")
    public AssetsCountVo assetCount() {
        return baseService.assetCount();
    }

    /**
     * 文生图
     *
     * @param:
     * @since: 2026/5/16
     */
    @Operation(summary = "文生图（异步）", description = "提交文生图任务，立即返回图片任务 ID；结果优先通过全局 SSE 事件 text_gen_image_result 推送，亦可 imageTask 低频轮询兜底")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.TEXT_GEN_IMAGE_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping("textGenImage")
    public R<String> textGenImage(@Valid @RequestBody TextGenImageDto info) {
        return R.ok(baseService.textGenImage(info));
    }

    @Operation(summary = "文生图任务查询", description = "根据图片任务 ID 轮询兜底：status 0-生成中，1-成功，2-失败；正常流程请监听 SSE text_gen_image_result")
    @PostMapping("imageTask")
    public AssetImgTaskVo imageTask(@Valid @RequestBody AssetImgTaskDto info) {
        return baseService.imageTask(info);
    }


    @Operation(summary = "文案创作（响应式SSE）", description = "type=1 AI 原创；type=2 爆款仿写（toneStyle、originTxt 必填，originTxt 作为参考样例）。流式返回 JSON 行。")
    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.COPYWRITING_CODE, consumeMode = ConsumeMode.CHECK_ONLY)
    @PostMapping(value = "copywriting", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> copywriting(@Valid @RequestBody AICopywritingCreationDto info) {
        return baseService.streamCopywriting(info);
    }


    @Operation(summary = "抖音视频数据爬取", description = "抖音视频数据爬取")
    @PostMapping(value = "douyingCrawlData")
    public DouyinVideoData douyingCrawlData(@Valid @RequestBody DouyingCrawlDataDto info) {
        return baseService.douyingCrawlData(info);
    }

    /**
     * 提取视频文案（响应式SSE）
     */
    @Operation(summary = "提取视频文案（响应式SSE）", description = "直连 SSE。通过 POST 请求，传入抖音视频 URL，流式返回 AI 识别出的视频文案内容。")
//    @TmpFeatureLimit(featureCode = TmpFeatureCodeEnum.EXTRACT_VIDEO_COPY_CODE)
    @PostMapping(value = "extractVideoCopywriting", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> extractVideoCopywriting(@Valid @RequestBody DouyingCrawlDataDto info) {
        return baseService.streamVideoCopywriting(info);
    }

}