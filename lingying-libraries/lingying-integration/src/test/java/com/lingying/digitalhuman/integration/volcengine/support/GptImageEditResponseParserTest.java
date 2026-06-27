package com.lingying.digitalhuman.integration.volcengine.support;

import com.lingying.digitalhuman.common.exception.BusinessException;
import com.lingying.digitalhuman.integration.aliyun.OssService;
import com.lingying.digitalhuman.integration.volcengine.config.GptImageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class GptImageEditResponseParserTest {

    @Mock
    private OssService ossService;

    @InjectMocks
    private GptImageSourceUrlValidator validator;

    private final GptImageProperties properties = new GptImageProperties();

    @BeforeEach
    void setUp() throws Exception {
        properties.setAllowResultUrlFetch(true);
        properties.setAllowResultHosts(List.of("api.openai.com"));
        properties.setBaseUrl("https://api.openai.com");
        var field = GptImageSourceUrlValidator.class.getDeclaredField("properties");
        field.setAccessible(true);
        field.set(validator, properties);
    }

    @Test
    void parseImageBytes_shouldDecodeB64Json() {
        byte[] raw = new byte[] {1, 2, 3};
        String json = "{\"data\":[{\"b64_json\":\"" + Base64.getEncoder().encodeToString(raw) + "\"}]}";
        byte[] parsed = GptImageEditResponseParser.parseImageBytes(json, validator, url -> {
            throw new IllegalStateException("should not fetch url");
        });
        assertArrayEquals(raw, parsed);
    }

    @Test
    void parseImageBytes_shouldDecodeDataUriB64Json() {
        byte[] raw = new byte[] {4, 5, 6};
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(raw);
        String json = "{\"data\":[{\"b64_json\":\"" + dataUri + "\",\"url\":\"https://api.openai.com/x.png\"}]}";
        byte[] parsed = GptImageEditResponseParser.parseImageBytes(json, validator, url -> {
            throw new IllegalStateException("should not fetch url");
        });
        assertArrayEquals(raw, parsed);
    }

    @Test
    void parseImageBytes_shouldFallbackToUrlWhenB64Invalid() {
        byte[] raw = new byte[] {7, 8, 9};
        String json = "{\"data\":[{\"b64_json\":\"not-valid-base64!!!\",\"url\":\"https://api.openai.com/tmp/out.png\"}]}";
        byte[] parsed = GptImageEditResponseParser.parseImageBytes(json, validator, url -> raw);
        assertArrayEquals(raw, parsed);
    }

    @Test
    void parseImageBytes_shouldFetchAllowedResultUrl() {
        byte[] raw = new byte[] {9, 8, 7};
        String json = "{\"data\":[{\"url\":\"https://api.openai.com/tmp/out.png\"}]}";
        byte[] parsed = GptImageEditResponseParser.parseImageBytes(json, validator, url -> raw);
        assertArrayEquals(raw, parsed);
    }

    @Test
    void parseImageBytes_shouldRejectWhenUrlModeDisabled() {
        properties.setAllowResultUrlFetch(false);
        String json = "{\"data\":[{\"url\":\"https://api.openai.com/tmp/out.png\"}]}";
        assertThrows(BusinessException.class,
                () -> GptImageEditResponseParser.parseImageBytes(json, validator, url -> new byte[] {1}));
    }

    @Test
    void sanitizeHttpError_shouldStripResponseBody() {
        assertEquals("HTTP 502",
                GptImageEditResponseParser.sanitizeHttpError(new IOException("HTTP 502 body=secret")));
    }
}
