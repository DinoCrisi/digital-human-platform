package com.lingying.digitalhuman.schedule.salescreative.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingying.digitalhuman.schedule.salescreative.config.SalesBrollSeedance2Properties;
import com.lingying.digitalhuman.schedule.salescreative.dto.BrollVideoGenerateItem;
import com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollTimelineAligner;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class SalesBrollSeedanceVideoServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void buildItemFromShot_usesShortAnchorDurationWhenNoExplicitDuration() {
        ObjectNode plan = planWithAnchor("短锚点文案");
        List<BrollVideoGenerateItem> results = service().generateBrollVideos(plan);
        assertEquals(SalesBrollTimelineAligner.BROLL_DURATION_MIN_SEC,
                results.get(0).getDurationSec(), 0.01);
    }

    @Test
    void buildItemFromShot_usesLongAnchorDurationWhenNoExplicitDuration() {
        ObjectNode plan = planWithAnchor("这是一段超过十二个字的较长锚点文案内容");
        List<BrollVideoGenerateItem> results = service().generateBrollVideos(plan);
        assertEquals(SalesBrollTimelineAligner.BROLL_DURATION_MAX_SEC,
                results.get(0).getDurationSec(), 0.01);
    }

    private ObjectNode planWithAnchor(String anchor) {
        ObjectNode plan = objectMapper.createObjectNode();
        ArrayNode shots = objectMapper.createArrayNode();
        ObjectNode shot = objectMapper.createObjectNode();
        shot.put("shotId", "broll-1");
        shot.put("scriptAnchor", anchor);
        shot.put("videoPrompt", "空镜提示词");
        shots.add(shot);
        plan.set("brollShots", shots);
        return plan;
    }

    private SalesBrollSeedanceVideoService service() {
        SalesBrollSeedance2Properties properties = new SalesBrollSeedance2Properties();
        return new SalesBrollSeedanceVideoService(
                properties, mock(com.lingying.digitalhuman.schedule.salescreative.service.broll.SalesBrollSeedance2HttpClient.class),
                Executors.newSingleThreadExecutor());
    }
}
