package com.lingying.digitalhuman.web.tmpfeaturelimit;

import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitBypassTokenService;
import com.lingying.digitalhuman.tmpfeaturelimit.TmpFeatureLimitProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TmpFeatureLimitBypassTokenServiceTest {

    @Test
    void issueAndVerify_shouldWork() {
        TmpFeatureLimitProperties props = enabledProps();
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        TmpFeatureLimitBypassTokenService svc = new TmpFeatureLimitBypassTokenService(props, clock);

        String token = svc.issueToken(100L, "sales-creative", 120);
        assertNotNull(token);

        TmpFeatureLimitBypassTokenService.VerifiedPayload payload = svc.verifyToken(token);
        assertNotNull(payload);
        assertEquals(100L, payload.userId);
        assertEquals("sales-creative", payload.purpose);
        assertTrue(payload.expMs > payload.iatMs);
        assertTrue(payload.allowedFeatureCodes.contains("IMG_GEN_DH"));
    }

    @Test
    void verifyToken_shouldFailWhenExpired() {
        TmpFeatureLimitProperties props = enabledProps();
        Clock issueClock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        TmpFeatureLimitBypassTokenService issuer = new TmpFeatureLimitBypassTokenService(props, issueClock);
        String token = issuer.issueToken(100L, "sales-creative", 1);

        Clock laterClock = Clock.fixed(Instant.ofEpochMilli(1_000_000L + 2_000L), ZoneOffset.UTC);
        TmpFeatureLimitBypassTokenService verifier = new TmpFeatureLimitBypassTokenService(props, laterClock);
        assertNull(verifier.verifyToken(token));
    }

    @Test
    void shouldBypass_shouldBeTrueOnlyWhenAllChecksPass() {
        TmpFeatureLimitProperties props = enabledProps();
        Clock clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneOffset.UTC);
        TmpFeatureLimitBypassTokenService svc = new TmpFeatureLimitBypassTokenService(props, clock);

        String token = svc.issueToken(100L, "sales-creative", 60);

        assertTrue(svc.shouldBypass(token, 100L, "/web/assetDigitalHuman/imgGenDH", "IMG_GEN_DH"));

        // wrong user
        assertFalse(svc.shouldBypass(token, 101L, "/web/assetDigitalHuman/imgGenDH", "IMG_GEN_DH"));
        // wrong path
        assertFalse(svc.shouldBypass(token, 100L, "/web/assetDigitalHuman/videoGenDH", "IMG_GEN_DH"));
        // wrong feature
        assertFalse(svc.shouldBypass(token, 100L, "/web/assetDigitalHuman/imgGenDH", "VIDEO_GEN_DH"));
    }

    private static TmpFeatureLimitProperties enabledProps() {
        TmpFeatureLimitProperties props = new TmpFeatureLimitProperties();
        props.setEnabled(true);

        TmpFeatureLimitProperties.Bypass bypass = new TmpFeatureLimitProperties.Bypass();
        bypass.setEnabled(true);
        bypass.setTokenSecret("test-secret");
        bypass.setTokenMaxTtlSeconds(300);
        bypass.setAllowedPurpose("sales-creative");
        bypass.setAllowedFeatureCodes(Set.of("IMG_GEN_DH", "TEXT_GEN_DH", "GEN_VIDEO_NORMAL"));
        bypass.setAllowedPaths(Set.of(
                "/web/assetDigitalHuman/imgGenDH",
                "/web/assetDigitalHuman/textGenDH",
                "/web/bizVideoProject/genVideo"
        ));
        props.setBypass(bypass);
        return props;
    }
}

