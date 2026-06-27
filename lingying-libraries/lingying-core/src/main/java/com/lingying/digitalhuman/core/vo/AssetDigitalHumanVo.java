package com.lingying.digitalhuman.core.vo;

import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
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
@Schema(name = "AssetDigitalHumanVo", description = "数字人形象表")
public class AssetDigitalHumanVo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 数字人唯一标识
     */
    @Schema(description = "数字人唯一标识")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @TableId(value = "id")
    private Long id;

    /**
     * 音色ID
     */

    @TableField("voice_id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    @Schema(description = "音色ID")
    private Long voiceId;

    /**
     * 数字人名称
     */
    @TableField("name")
    @Schema(description = "数字人名称")
    private String name;

    /**
     * 生成方式: 1-视频生, 2-照片生, 3-文本生
     */
    @TableField("gen_type")
    @Schema(description = "生成方式: 1-视频生, 2-照片生, 3-文本生")
    private Integer genType;

    @TableField("ai_provider_code")
    @Schema(description = "图生视频 AI 厂商编码")
    private String aiProviderCode;

    @TableField("dh_provider_code")
    @Schema(description = "数字人厂商编码")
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
     * 异常状态详情
     */
    @TableField("error_msg")
    @Schema(description = "异常状态详情")
    private String errorMsg;

    @Schema(description = "失败原因（用户可读）")
    private String userErrorMsg;

    /**
     * 是否公共资源: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共资源: 0-否, 1-是")
    private Integer isPublic;

    /**
     * 训练视频URL
     */
    @TableField("training_video_url")
    @Schema(description = "训练视频URL")
    private String trainingVideoUrl;

    /**
     * 第三方数字人ID
     */
    @TableField("thirdparty_id")
    @Schema(description = "第三方数字人ID")
    private String thirdpartyId;

    @NotNull(message = "是否启用声音克隆 0 不克隆 1 克隆")
    @TableField("voice_clone")
    private Integer voiceClone;

    public boolean needCloneVoice() {
        return ObjUtil.equal(voiceClone, 1);
    }
}
