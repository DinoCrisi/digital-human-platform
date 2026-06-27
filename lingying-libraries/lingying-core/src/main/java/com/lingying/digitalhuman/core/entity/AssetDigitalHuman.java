package com.lingying.digitalhuman.core.entity;

import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.annotation.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * 数字人形象表
 * </p>
 *
 * @author codegen
 * @since 2026-05-11
 */
@Getter
@Setter
@ToString
@TableName("t_asset_digital_human")
@Schema(name = "AssetDigitalHuman", description = "数字人形象表")
public class AssetDigitalHuman implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 数字人唯一标识
     */
    @Schema(description = "数字人唯一标识")
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 所属用户ID (0为系统公共)
     */
    @TableField(value = "user_id", fill = FieldFill.INSERT)
    @Schema(description = "所属用户ID (0为系统公共)")
    private Long userId;

    /**
     * 数字人名称
     */
    @TableField("name")
    @Schema(description = "数字人名称")
    private String name;

    /**
     * 训练视频URL
     */
    @TableField("training_video_url")
    @Schema(description = "数字人名称")
    private String trainingVideoUrl;

    /**
     * 生成方式: 1-视频生, 2-照片生, 3-文本生
     */
    @TableField("gen_type")
    @Schema(description = "生成方式: 1-视频生, 2-照片生, 3-文本生")
    private Integer genType;

    @TableField("ai_provider_code")
    @Schema(description = "图生视频 AI 厂商编码（文生/图生数字人）")
    private String aiProviderCode;

    @TableField("dh_provider_code")
    @Schema(description = "数字人训练/合成厂商编码")
    private String dhProviderCode;

    /**
     * 性别: 0-不限, 1-男, 2-女
     */
    @TableField("gender")
    @Schema(description = "性别: 0-不限, 1-男, 2-女")
    private Integer gender;

    /**
     * 年龄段标签
     */
    @TableField("age_group")
    @Schema(description = "年龄段标签")
    private Integer ageGroup;

    /**
     * 职业标签
     */
    @TableField("occupation")
    @Schema(description = "职业标签")
    private Integer occupation;

    /**
     * 状态: 0-生成中, 1-正常, 2-失败, 3-授权失败
     */
    @TableField("status")
    @Schema(description = "状态: 0-生成中, 1-生成成功, 2-生成失败, 3-授权失败")
    private Integer status;

    /**
     * 封面/预览图URL
     */
    @TableField("cover_url")
    @Schema(description = "封面/预览图URL")
    private String coverUrl;

    /**
     * 第三方数字人ID
     */
    @TableField("thirdparty_id")
    @Schema(description = "第三方数字人ID")
    private String thirdpartyId;

    /**
     * 异常状态详情
     */
    @TableField("error_msg")
    @Schema(description = "异常状态详情")
    private String errorMsg;

    /**
     * 第三方视频生成任务ID（图生视频）
     */
    @TableField("thirdparty_video_task_code")
    @Schema(description = "第三方视频生成任务ID（图生视频）")
    private String thirdpartyVideoTaskCode;

    /**
     * 视频选用的模型ID（t_ai_model）
     **/
    @Schema(description = "视频选用的模型ID（t_ai_model）")
    @TableField("video_model_id")
    private Long videoModelId;

    /**
     * 视频生成提示词
     **/
    @Schema(description = "视频生成提示词")
    @TableField("video_prompt")
    private String videoPrompt;

    /**
     * 视频文案
     **/
    @Schema(description = "视频文案")
    @TableField("video_spoken_script")
    private String videoSpokenScript;

    /**
     * 是否公共资源: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共资源: 0-否, 1-是")
    private Integer isPublic;

    @Schema(description = "是否启用声音克隆 0 不克隆 1 克隆")
    @TableField("voice_clone")
    private Integer voiceClone;

    @TableLogic
    @Schema(description = "软删除标记 0 未删除 1 已删除")
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @Schema(description = "创建时间")
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    public boolean needCloneVoice() {
        return ObjUtil.equal(voiceClone, 1);
    }
}
