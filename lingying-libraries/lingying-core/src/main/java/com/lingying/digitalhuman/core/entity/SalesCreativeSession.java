package com.lingying.digitalhuman.core.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("t_sales_creative_session")
@Schema(name = "SalesCreativeSession", description = "销售创作台会话索引")
public class SalesCreativeSession implements Serializable {

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("biz_date")
    private LocalDate bizDate;

    private String title;

    @TableField("last_params_json")
    private String lastParamsJson;

    @TableField("archive_status")
    private String archiveStatus;

    @TableField("oss_archive_key")
    private String ossArchiveKey;

    @TableField("oss_archive_url")
    private String ossArchiveUrl;

    @TableField("archive_checksum")
    private String archiveChecksum;

    @TableField("message_count")
    private Integer messageCount;

    @TableField("last_access_at")
    private LocalDateTime lastAccessAt;

    @TableField("last_message_at")
    private LocalDateTime lastMessageAt;

    @TableField("archived_at")
    private LocalDateTime archivedAt;

    @TableLogic
    @TableField(value = "is_deleted", fill = FieldFill.INSERT)
    private Integer isDeleted;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
