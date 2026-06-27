package com.lingying.digitalhuman.core.base;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.util.StringUtils;

import java.io.Serializable;

/**
 * 基础分页DTO
 *
 * @since: 2026/5/12
 */
@Data
@Schema(name = "BasePageDto", description = "基础分页请求传输对象")
public class BasePageDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 当前页
     **/
    @Schema(
            description = "当前页码",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED,
            defaultValue = "1",
            minimum = "1"
    )
    private Long current = 1L;

    /**
     * 分页大小
     **/
    @Schema(
            description = "每页展示条数",
            example = "10",
            requiredMode = Schema.RequiredMode.REQUIRED,
            defaultValue = "10",
            maximum = "100"
    )
    private Long size = 10L;

    /**
     * 转换为 MyBatis-Plus 的 Page 对象
     *
     * @param <T> 实体泛型
     * @return Page<T>
     */
    public <T> Page<T> toPage() {
        long pageCurrent = this.current != null && this.current > 0 ? this.current : 1L;
        long pageSize = this.size != null && this.size > 0 ? this.size : 10L;
        // MyBatis-Plus 在 size <= 0 时会关闭分页并返回全量数据，必须拦截
        pageSize = Math.min(pageSize, 100L);
        return new Page<>(pageCurrent, pageSize);
    }
}