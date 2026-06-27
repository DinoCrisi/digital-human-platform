package com.lingying.digitalhuman.core.vo;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 音色库表
 * </p>
 *
 * @author codegen
 * @since 2026-05-07
 */
@Getter
@Setter
@ToString
@TableName("t_asset_voice")
@Schema(name = "AssetVoiceVo", description = "音色库表")
public class AssetVoiceVo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 音色唯一标识
     */
    @Schema(description = "音色唯一标识")
    @TableId(value = "id")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long id;

    /**
     * 音色名称
     */
    @TableField("name")
    @Schema(description = "音色名称")
    private String name;

    /**
     * 训练状态 0 训练中 1 训练成功 2 训练失败
     */
    @TableField("status")
    @Schema(description = "训练状态 0 训练中 1 训练成功 2 训练失败")
    private Integer status;

    /**
     * 音色描述
     */
    @TableField("description")
    @Schema(description = "音色描述")
    private String description;

    /**
     * 音频文件URL
     */
    @TableField("audio_url")
    @Schema(description = "音频文件URL")
    private String audioUrl;

    /**
     * 是否公共音色: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共音色: 0-否, 1-是")
    private Integer isPublic;

    /**
     * 数字人名称
     **/
    @Schema(description = "数字人名称（多个,分隔）")
    private String digitalHumanNames;

    /**
     * 数字人ID（和数字人名称一一对应）
     * 数字人A,数字人B
     * 数字人IDA，数字人IDB
     **/
    @Schema(description = "数字人ID（多个,分隔）")
    private String digitalHumanIds;

    /**
     * 解析数字人名称和ID，返回对象列表
     * @return 数字人记录列表
     */
    public List<DigitalHumanRecord> getDigitalHumans() {
        List<DigitalHumanRecord> records = new ArrayList<>();

        // 校验空值
        if (digitalHumanNames == null || digitalHumanIds == null ||
                digitalHumanNames.isBlank() || digitalHumanIds.isBlank()) {
            return records;
        }

        // 按逗号拆分
        String[] names = digitalHumanNames.split(",");
        String[] ids = digitalHumanIds.split(",");

        // 取两者最小长度进行遍历，防止数组越界
        int length = Math.min(names.length, ids.length);
        for (int i = 0; i < length; i++) {
            // trim() 用于去除拆分后可能存在的空格
            records.add(new DigitalHumanRecord(names[i].trim(), ids[i].trim()));
        }

        return records;
    }

    /**
     * 数字人记录模型
     */
    public record DigitalHumanRecord(String digitalHumanName, String digitalHumanId) {}
}