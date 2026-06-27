package com.lingying.digitalhuman.schedule.salescreative.service.broll;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SalesBrollVideoPromptRefinerTest {

    @Test
    void detectSceneType_historicalEvent() {
        assertEquals(SalesBrollVideoPromptRefiner.SceneType.HISTORICAL_EVENT,
                SalesBrollVideoPromptRefiner.detectSceneType("结果赶上辛亥革命战乱，商路全断", "动荡街景"));
    }

    @Test
    void detectSceneType_objectAction() {
        assertEquals(SalesBrollVideoPromptRefiner.SceneType.OBJECT_ACTION,
                SalesBrollVideoPromptRefiner.detectSceneType("公司周转缺钱就押房子、卖理财", "押房画面"));
    }

    @Test
    void assembleFromShotBrief_followsVideoGoldenOrder() {
        String prompt = SalesBrollVideoPromptRefiner.assembleFromShotBrief(
                "hands currently sealing contract on desk",
                "45-degree side key light, 30% highlights",
                "85mm close-up slow push-in, off-center framing",
                "blurred paper edge foreground, desk mid-ground",
                "matte paper texture, subtle film grain",
                "low saturation documentary tone",
                "no human face");
        assertTrue(prompt.startsWith("Vertical 9:16 documentary b-roll"));
        int cameraIdx = prompt.indexOf("85mm");
        int subjectIdx = prompt.indexOf("hands currently sealing");
        int lightingIdx = prompt.indexOf("45-degree");
        assertTrue(cameraIdx >= 0 && subjectIdx > cameraIdx,
                "camera should precede subject: " + prompt);
        assertTrue(lightingIdx > subjectIdx, "lighting should follow subject: " + prompt);
        assertTrue(prompt.contains("foreground"));
        assertTrue(prompt.contains("low saturation"));
    }

    @Test
    void assembleFromShotBriefNode_parsesJsonFields() {
        ObjectNode brief = JsonNodeFactory.instance.objectNode();
        brief.put("subjectAction", "dust drifting on empty street");
        brief.put("lighting", "side backlight with volume dust");
        brief.put("lensMovement", "35mm slow pan");
        brief.put("environmentLayers", "foreground blur, deep background haze");
        brief.put("materialDetail", "subtle film grain");
        brief.put("negatives", "no human face");

        String prompt = SalesBrollVideoPromptRefiner.assembleFromShotBriefNode(brief);
        assertTrue(prompt.contains("dust drifting"));
        assertTrue(prompt.contains("35mm"));
    }

    @Test
    void buildFromAnchorAndIntent_notWeakForHistoricalAnchor() {
        String anchor = "结果赶上辛亥革命战乱，商路全断";
        String visual = "1910s 动荡街景，商铺关门";
        String prompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(anchor, visual);
        assertFalse(SalesBrollVideoPromptRefiner.isWeakPrompt(prompt, anchor, visual),
                "structured template should pass quality check: " + prompt);
        assertTrue(SalesBrollVideoPromptRefiner.hasLightDirection(prompt));
        assertTrue(SalesBrollVideoPromptRefiner.hasShotSize(prompt));
    }

    @Test
    void isWeakPrompt_rejectsVaguePhrase() {
        String vague = "Vertical 9:16 documentary b-roll, beautiful emotional cinematic mood scene, stunning scenery";
        assertTrue(SalesBrollVideoPromptRefiner.isWeakPrompt(vague, "测试", "测试"));
    }

    @Test
    void fillDefaultPlanningHints_fillsMissingFields() {
        ObjectNode shot = JsonNodeFactory.instance.objectNode();
        shot.put("scriptAnchor", "公司周转缺钱就押房子、卖理财");
        shot.put("visualIntent", "押房画面");

        SalesBrollVideoPromptRefiner.fillDefaultPlanningHints(shot,
                shot.path("scriptAnchor").asText(""), shot.path("visualIntent").asText(""));

        assertEquals("OBJECT_ACTION", shot.path(SalesBrollVideoPromptRefiner.FIELD_SCENE_TYPE).asText());
        assertFalse(shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_SHOT_SIZE).asText("").isBlank());
        assertFalse(shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_LIGHTING).asText("").isBlank());
        assertFalse(shot.path(SalesBrollVideoPromptRefiner.FIELD_SUGGESTED_MOOD).asText("").isBlank());
    }

    @Test
    void weakPromptReasons_detectsBlockedPhrase() {
        List<String> reasons = SalesBrollVideoPromptRefiner.weakPromptReasons(
                "Vertical 9:16 documentary b-roll, hands placing key, 45-degree side key light, "
                        + "50mm medium shot, slow push-in, blurred foreground, tearing map on desk",
                "押房", "钥匙", 120, List.of("tearing map"));
        assertTrue(reasons.contains("blocked_phrase"));
    }

    @Test
    void polish_addsMissingDimensions() {
        String raw = "Vertical 9:16 documentary b-roll, hands placing key on desk";
        String polished = SalesBrollVideoPromptRefiner.polish(raw, "把钥匙放在桌上", "钥匙特写", 120);
        assertTrue(SalesBrollVideoPromptRefiner.hasLightDirection(polished));
        assertTrue(SalesBrollVideoPromptRefiner.hasShotSize(polished));
        assertTrue(polished.contains("no human face") || polished.contains("no face"));
    }

    @Test
    void polish_respectsMaxWords() {
        String longPrompt = "Vertical 9:16 documentary b-roll, " + "word ".repeat(150);
        String capped = SalesBrollVideoPromptRefiner.polish(longPrompt, "测试", "测试", 80);
        assertTrue(capped.split("\\s+").length <= 80);
    }

    @Test
    void polish_enrichesFingerTraceBelowText() {
        String anchor = "指尖划过「终身年金」字样";
        String visual = "合同特写，指尖在「终身年金」四字下方从左向右划过";
        String vague = "Vertical 9:16 documentary b-roll, close-up, fingertip tracing over annuity text";
        String polished = SalesBrollVideoPromptRefiner.polish(vague, anchor, visual, 120);
        assertTrue(SalesBrollVideoPromptRefiner.hasActionPath(polished), polished);
        assertTrue(polished.toLowerCase().contains("left to right")
                || polished.toLowerCase().contains("left-to-right"));
        assertTrue(polished.toLowerCase().contains("below")
                || polished.toLowerCase().contains("baseline"));
    }

    @Test
    void isWeakPrompt_flagsVagueTraceWithoutPath() {
        String prompt = "Vertical 9:16 documentary b-roll, 85mm close-up, fingertip tracing over contract text, "
                + "45-degree side key light, slow push-in, blurred foreground edge, no human face visible";
        List<String> reasons = SalesBrollVideoPromptRefiner.weakPromptReasons(
                prompt, "指尖划过「终身年金」字样", "合同页特写", 120, List.of());
        assertTrue(reasons.contains("missing_action_path"));
    }

    @Test
    void buildFromAnchorAndIntent_includesHorizontalTraceKinematics() {
        String prompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(
                "指尖划过「终身年金」字样", "指尖在字样下方从左向右划过");
        assertTrue(SalesBrollVideoPromptRefiner.hasActionPath(prompt), prompt);
        assertFalse(SalesBrollVideoPromptRefiner.isWeakPrompt(
                prompt, "指尖划过「终身年金」字样", "指尖在字样下方从左向右划过"));
    }

    @Test
    void isWeakPrompt_rejectsDocumentSlidingAlone() {
        String prompt = "Vertical 9:16 documentary b-roll, 85mm close-up, contract slides across worn desk, "
                + "45-degree side key light, slow push-in, blurred foreground, no human face visible";
        List<String> reasons = SalesBrollVideoPromptRefiner.weakPromptReasons(
                prompt, "把合同推给对方", "合同在桌上滑动", 120, List.of());
        assertTrue(reasons.contains("risky_self_motion"));
    }

    @Test
    void polish_addsCausalAgentForObjectScene() {
        String vague = "Vertical 9:16 documentary b-roll, close-up, contract on desk, 50mm shot";
        String polished = SalesBrollVideoPromptRefiner.polish(vague, "把钥匙放在桌上", "手部将钥匙放在桌面", 120);
        assertTrue(SalesBrollVideoPromptRefiner.hasCausalAgent(polished), polished);
        assertFalse(SalesBrollVideoPromptRefiner.hasRiskySelfMotion(polished));
    }

    @Test
    void buildFromAnchorAndIntent_includesFilmRealismCues() {
        String prompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(
                "把钥匙放在桌上", "手部将钥匙放在桌面");
        assertTrue(SalesBrollVideoPromptRefiner.hasFilmRealismCue(prompt), prompt);
    }

    @Test
    void buildFromAnchorAndIntent_historicalDustHasWindCause() {
        String prompt = SalesBrollVideoPromptRefiner.buildFromAnchorAndIntent(
                "结果赶上辛亥革命战乱", "1910s 动荡街景尘埃飘动");
        assertTrue(SalesBrollVideoPromptRefiner.hasCausalAgent(prompt), prompt);
        assertTrue(prompt.toLowerCase().contains("wind") || prompt.toLowerCase().contains("sunbeam"));
    }
}
