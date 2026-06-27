package com.lingying.digitalhuman.core.base;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingying.digitalhuman.core.dto.VideoProjectQueryDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BasePageDtoTest {

    @Test
    void toPage_rejectsNonPositiveSize() {
        VideoProjectQueryDto query = new VideoProjectQueryDto();
        query.setSize(-1L);
        Page<Object> page = query.toPage();
        assertEquals(10L, page.getSize());
    }

    @Test
    void toPage_capsSizeAt100() {
        VideoProjectQueryDto query = new VideoProjectQueryDto();
        query.setSize(500L);
        Page<Object> page = query.toPage();
        assertEquals(100L, page.getSize());
    }

    @Test
    void videoProjectQueryDto_defaultsToSize30() {
        VideoProjectQueryDto query = new VideoProjectQueryDto();
        Page<Object> page = query.toPage();
        assertEquals(30L, page.getSize());
        assertEquals(1L, page.getCurrent());
    }

    @Test
    void videoProjectQueryDto_respectsExplicitPagination() {
        VideoProjectQueryDto query = new VideoProjectQueryDto();
        query.setCurrent(2L);
        query.setSize(30L);
        Page<Object> page = query.toPage();
        assertEquals(30L, page.getSize());
        assertEquals(2L, page.getCurrent());
    }
}
