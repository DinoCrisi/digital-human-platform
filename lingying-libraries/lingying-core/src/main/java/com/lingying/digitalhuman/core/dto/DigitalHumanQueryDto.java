package com.lingying.digitalhuman.core.dto;

import com.baomidou.mybatisplus.annotation.TableField;
import com.lingying.digitalhuman.core.base.BasePageDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 视频生数字人
 *
 * @since: 2026/5/11
 */
@Data
@Schema(name = "DigitalHumanQueryDto", description = "视频生数字人")
public class DigitalHumanQueryDto extends BasePageDto {


    /**
     * 生成方式: 1-视频生, 2-照片生, 3-文本生
     */
    @TableField("gen_type")
    @Schema(description = "生成方式: 1-视频生, 2-照片生, 3-文本生 null 查询全部")
    private Integer genType;


    /**
     * 数字人名称
     */
    @TableField("name")
    @Schema(description = "数字人名称")
    private String name;

    /**
     * 状态: 0-生成中, 1-正常, 2-失败, 3-授权失败
     */
    @TableField("status")
    @Schema(description = "状态: 0-处理中, 1-就绪, 2-处理失败 null 查询全部（音色绑定数字人这个参数必须是1）")
    private List<Integer> status;

    /**
     * 是否公共数字人: 0-否, 1-是
     */
    @TableField("is_public")
    @Schema(description = "是否公共数字人: 0-否, 1-是 null 查询全部（音色绑定数字人这个参数必须是0）")
    private Integer isPublic;

    @Schema(description = "性别 系统字典 gender")
    private Integer gender;

    @Schema(description = "年龄范围 系统字典 age_range")
    private Integer ageRange;

    @Schema(description = "职业 系统字典 profession")
    private Integer profession;


    @Schema(description = "用户ID", hidden = true)
    private Long userId;

    @Schema(description = "音色ID（查询结果不会有绑定这个音色的数字人-用于音色绑定数字人功能）")
    private Long voiceId;

    @Schema(description = "是否根据使用次数进行排序 1 是 0 否")
    private Integer orderByUseCount;

}
