package com.lingying.digitalhuman.web.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lingying.digitalhuman.core.dto.*;
import com.lingying.digitalhuman.core.entity.AssetVoice;
import com.lingying.digitalhuman.core.vo.AssetVoiceVo;
import jakarta.validation.constraints.NotNull;

/**
 * <p>
 * 音色库表 服务类
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
public interface IAssetVoiceService extends IService<AssetVoice> {

    /**
     * 新增音色
     *
     * @param:
     * @since: 2026/5/11
     */
    void addVoice(AssetVoiceSaveDto info);

    /**
     * 音色列表
     *
     * @param:
     * @since: 2026/5/11
     */
    Page<AssetVoiceVo> listVoice(AssetVoiceQueryDto query);

    /**
     * 删除音色
     *
     * @param:
     * @since: 2026/5/12
     */
    void deleteVoice(AssetVoiceDeleteDto info);

    /**
     * 编辑音色（当前支持名称）
     */
    void editVoice(AssetVoiceUpdateDto info);

    /**
     * 绑定数字人
     *
     * @param:
     * @since: 2026/5/11
     */
    void bindDigitalHuman(AssetVoiceBindDto info);

    /**
     * 解绑数字人（单个）
     *
     * @param:
     * @since: 2026/5/11
     */
    void unbindDigitalHuman(AssetVoiceUnbindDto info);

    /**
     * 检查音色是否可用
     * @param:
     * @since: 2026/5/14
     */
    AssetVoice checkVoice(Long voiceId);

    /**
     * 按 ID 查询音色，忽略逻辑删除（作品重试、续跑专用，允许 is_tmp=1）。
     */
    AssetVoice queryByIdAny(Long voiceId);
}
