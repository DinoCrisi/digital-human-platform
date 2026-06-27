package com.lingying.digitalhuman.schedule.salescreative.service;

import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.schedule.salescreative.dto.SalesBrollComposeInsert;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SalesBrollVideoComposeServiceTest {

    @Test
    void sortAndValidateInsertFrames_rejectsNullStartFrame() {
        SalesBrollComposeInsert insert = new SalesBrollComposeInsert();
        insert.setShotId("b1");
        insert.setBrollVideoUrl("https://example.com/b1.mp4");
        insert.setInsertEndFrame(120);

        assertThrows(BusinessException.class,
                () -> SalesBrollVideoComposeService.sortAndValidateInsertFrames(List.of(insert)));
    }

    @Test
    void sortAndValidateInsertFrames_sortsByStartFrame() {
        SalesBrollComposeInsert second = insert("b2", 180, 300);
        SalesBrollComposeInsert first = insert("b1", 60, 120);
        List<SalesBrollComposeInsert> inserts = new ArrayList<>(List.of(second, first));

        List<SalesBrollComposeInsert> sorted =
                SalesBrollVideoComposeService.sortAndValidateInsertFrames(inserts);

        assertEquals("b1", sorted.get(0).getShotId());
        assertEquals("b2", sorted.get(1).getShotId());
    }

    private static SalesBrollComposeInsert insert(String shotId, int start, int end) {
        SalesBrollComposeInsert insert = new SalesBrollComposeInsert();
        insert.setShotId(shotId);
        insert.setBrollVideoUrl("https://example.com/" + shotId + ".mp4");
        insert.setInsertStartFrame(start);
        insert.setInsertEndFrame(end);
        return insert;
    }
}
