package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalesBrollVisualIntentRefinerTest {

    @Test
    void isMetaphorOnly_detectsTornMapForWarAnchor() {
        String anchor = "结果赶上辛亥革命战乱，商路全断";
        String visual = "泛黄的手绘商路地图被手部撕成两半的特写";
        assertTrue(SalesBrollVisualIntentRefiner.isMetaphorOnly(anchor, visual));
        assertFalse(SalesBrollVisualIntentRefiner.hasAdequateLiteralBinding(anchor, visual));
    }

    @Test
    void normalizeAndRepair_fixesMetaphorIntent() {
        String anchor = "结果赶上辛亥革命战乱，商路全断";
        String visual = "泛黄的手绘商路地图被手部撕成两半的特写";
        ObjectNode shot = JsonNodeFactory.instance.objectNode();
        String repaired = SalesBrollVisualIntentRefiner.normalizeAndRepair(anchor, visual, shot);
        assertTrue(repaired.contains("战乱") || repaired.contains("革命"));
        assertTrue(shot.has(SalesBrollVisualIntentAssembler.FIELD_INTENT_BRIEF));
    }

    @Test
    void weakIntentReasons_flagsMissingLighting() {
        String anchor = "公司周转缺钱就押房子";
        String visual = "拍一个房子";
        List<String> reasons = SalesBrollVisualIntentRefiner.weakIntentReasons(anchor, visual);
        assertTrue(reasons.contains("missing_lighting") || reasons.contains("missing_shot_size"));
    }

    @Test
    void assembler_buildsStructuredVisualIntent() {
        ObjectNode shot = JsonNodeFactory.instance.objectNode();
        String anchor = "每个月都有一笔钱准时打到你账户上";
        ObjectNode brief = SalesBrollVisualIntentAssembler.ensureIntentBrief(shot, anchor);
        SalesBrollVisualIntentAssembler.applyIntentBriefToShot(shot, brief, anchor);
        String visual = shot.path("visualIntent").asText("");
        assertTrue(visual.contains("主体"));
        assertTrue(visual.contains("光线"));
    }
}
