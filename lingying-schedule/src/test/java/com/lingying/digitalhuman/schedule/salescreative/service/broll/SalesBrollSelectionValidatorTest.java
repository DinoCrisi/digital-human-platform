package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalesBrollSelectionValidatorTest {

    @Test
    void filterTooCloseAnchors_dropsConsecutiveSentencePair() {
        String script = "第一句内容比较长一些用于测试间距过滤逻辑。"
                + "公司周转缺钱就押房子、卖理财。"
                + "把家庭资产和公司资产混得一塌糊涂。"
                + "第四句内容也需要足够长才能通过过滤器校验。";

        ArrayNode shots = JsonNodeFactory.instance.arrayNode();
        shots.add(shot("broll-3", "公司周转缺钱就押房子、卖理财", "押房画面", "具象"));
        shots.add(shot("broll-4", "把家庭资产和公司资产混得一塌糊涂", "混账画面", "具象"));

        ArrayNode filtered = SalesBrollSelectionValidator.filterPlanningAnchors(shots, script);
        assertEquals(1, filtered.size());
    }

    @Test
    void filterTooCloseAnchors_dropsConsecutiveCommaClauses() {
        String script = "公司周转缺钱就押房子、卖理财，把家庭资产和公司资产混得一塌糊涂。";

        ArrayNode shots = JsonNodeFactory.instance.arrayNode();
        shots.add(shot("broll-1", "公司周转缺钱就押房子、卖理财", "押房画面", "具象"));
        shots.add(shot("broll-2", "把家庭资产和公司资产混得一塌糊涂", "混账画面", "具象"));

        ArrayNode filtered = SalesBrollSelectionValidator.filterPlanningAnchors(shots, script);
        assertEquals(1, filtered.size());
    }

    @Test
    void filterTooCloseAnchors_keepsWellSpacedSentences() {
        String script = "片头钩子句内容足够长不宜选为空镜。"
                + "第二句是中间过渡句。"
                + "第三句也是过渡句。"
                + "第四句过渡句。"
                + "第五句内容足够长可以保留为空镜。"
                + "第六句过渡。"
                + "第七句过渡句。"
                + "第八句内容也足够长可以保留为空镜。";

        ArrayNode shots = JsonNodeFactory.instance.arrayNode();
        shots.add(shot("broll-1", "第五句内容足够长可以保留为空镜", "画面1", "具象"));
        shots.add(shot("broll-2", "第八句内容也足够长可以保留为空镜", "画面2", "具象"));

        ArrayNode filtered = SalesBrollSelectionValidator.filterPlanningAnchors(shots, script);
        assertEquals(2, filtered.size());
    }

    @Test
    void filterHookZoneAnchors_dropsOpeningClause() {
        String script = "清代江南的苏绣匠人，订单排到半年后，" + "甲".repeat(80);

        ArrayNode shots = JsonNodeFactory.instance.arrayNode();
        shots.add(shot("broll-1", "清代江南的苏绣匠人", "苏绣画面", "具象"));
        shots.add(shot("broll-2", "订单排到半年后", "订单画面", "具象"));

        double videoSec = SalesBrollTimelineAligner.estimateDurationSec(script);
        ArrayNode filtered = SalesBrollSelectionValidator.filterHookZoneAnchors(shots, script, videoSec);
        assertTrue(filtered.size() < shots.size());
        for (int i = 0; i < filtered.size(); i++) {
            String anchor = filtered.get(i).path("scriptAnchor").asText();
            assertFalse(SalesBrollTimelineAligner.isHookZoneAnchor(script, anchor, videoSec));
        }
    }

    @Test
    void repairVisualIntentForRevolutionAnchor() {
        String anchor = "结果赶上辛亥革命战乱，商路全断";
        String visual = "泛黄的手绘商路地图被手部撕成两半的特写";
        String repaired = SalesBrollSelectionValidator.repairVisualIntentIfNeeded(anchor, visual);
        assertTrue(repaired.contains("战乱") || repaired.contains("革命"));
        assertFalse(repaired.equals(visual));
    }

    private static ObjectNode shot(String id, String anchor, String visual, String reason) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("shotId", id);
        node.put("scriptAnchor", anchor);
        node.put("visualIntent", visual);
        node.put("selectionReason", reason);
        return node;
    }
}
