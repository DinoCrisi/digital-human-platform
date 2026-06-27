package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetDigitalHuman;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanTaskStatusVo;
import com.lingying.digitalhuman.core.vo.AssetDigitalHumanVo;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Set;

/**
 * <p>
 * 数字人形象表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
public interface IAssetDigitalHumanService extends IService<AssetDigitalHuman> {

    /**
     * 视频生数字人
     *
     * @param: info 信息
     * @since: 2026/5/12
     */
    String videoGenDH(VideoGenDHDto info);

    /**
     * 数字人列表
     *
     * @param:
     * @since: 2026/5/12
     */
    Page<AssetDigitalHumanVo> dhList(DigitalHumanQueryDto query);

    /**
     * 获取和音色绑定的数字人列表
     *
     * @param:
     * @since: 2026/5/12
     */
    List<AssetDigitalHumanVo> listByVoiceId(Long voiceId);

    /**
     * 绑定音色（批量解绑或绑定）
     *
     * @param:
     * @since: 2026/5/12
     */
//    void bindOrUnbindVoice(Long voiceId, Set<Long> digitalHumanIds);

    /**
     * 解绑音色（单个）
     *
     * @param:
     * @since: 2026/5/13
     */
    void unbindVoice(Long voiceId, Long digitalHumanId);

    /**
     * 绑定音色（只做绑定）
     *
     * @param:
     * @since: 2026/5/13
     */
    void bindVoice(Long voiceId, Set<Long> digitalHumanIds);

    /**
     * 删除数字人
     *
     * @param:
     * @since: 2026/5/13
     */
    void deleteDH(DigitalHumanDeleteDto info);

    /**
     * 编辑数字人（当前支持名称）
     */
    void editDH(DigitalHumanUpdateDto info);

    /**
     * 检查数字人是否可用
     * @param:
     * @since: 2026/5/14
     */
    AssetDigitalHuman checkDigitalHuman(Long id);

    /**
     * 数字人新增使用次数
     * @param:
     * @since: 2026/5/15
     */
    void addUse(Long digitalHumanId, Long userId);

    /**
     * 推荐数字人
     *
     * @param userId
     * @param:
     * @since: 2026/5/15
     */
    List<AssetDigitalHumanVo> recommendDH(Long userId);

    /**
     * 文字生数字人
     * @param:
     * @since: 2026/5/16
     */
    Long textGenDH(TextGenDHDto info);

    /**
     * 图生数字人
     * @param:
     * @since: 2026/5/16
     */
    Long imgGenDH(ImgGenDHDto info);

    /**
     * 图片优化（异步）
     */
    String optimizeImage(OptimizeImageDto info);

    /**
     * 图生数字人落库（不投递 MQ），供销售创作台一体化任务由 schedule 编排执行。
     */
    Long prepareImgGenDigitalHumanForSales(ImgGenDHDto info);

    /**
     * 数字人重试（失败后重新发起生成流程）
     */
    String retry(DigitalHumanRetryDto info);

    /**
     * 按 ID 列表批量查询数字人任务状态（轮询/SSE 兜底）
     */
    List<AssetDigitalHumanTaskStatusVo> listTaskStatus(TaskStatusBatchQueryDto query);
}
