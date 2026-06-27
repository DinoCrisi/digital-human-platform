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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GptImageSourceUrlValidatorTest {

    @Mock
    private OssService ossService;

    @InjectMocks
    private GptImageSourceUrlValidator validator;

    private final GptImageProperties properties = new GptImageProperties();

    @BeforeEach
    void setUp() throws Exception {
        properties.setAllowSourceHosts(List.of("cdn.example.com"));
        properties.setAllowResultUrlFetch(false);
        properties.setBaseUrl("https://api.openai.com");
        var field = GptImageSourceUrlValidator.class.getDeclaredField("properties");
        field.setAccessible(true);
        field.set(validator, properties);
    }

    @Test
    void assertAllowedSourceUrl_shouldAcceptWhitelistedHttpsImage() {
        assertDoesNotThrow(() -> validator.assertAllowedSourceUrl("https://cdn.example.com/a.png"));
    }

    @Test
    void assertAllowedSourceUrl_shouldAcceptOwnBucketUrl() {
        when(ossService.isOwnBucketUrl(anyString())).thenReturn(true);
        assertDoesNotThrow(() -> validator.assertAllowedSourceUrl("https://bucket.oss.com/a.jpg"));
    }

    @Test
    void assertAllowedSourceUrl_shouldRejectHttp() {
        assertThrows(BusinessException.class,
                () -> validator.assertAllowedSourceUrl("http://cdn.example.com/a.png"));
    }

    @Test
    void assertAllowedSourceUrl_shouldRejectUnsupportedExtension() {
        assertThrows(BusinessException.class,
                () -> validator.assertAllowedSourceUrl("https://cdn.example.com/a.gif"));
    }

    @Test
    void assertAllowedResultUrl_shouldRejectWhenDisabled() {
        assertThrows(BusinessException.class,
                () -> validator.assertAllowedResultUrl("https://api.openai.com/out.png"));
    }

    @Test
    void assertAllowedResultUrl_shouldAcceptGatewayHostWhenEnabled() {
        properties.setAllowResultUrlFetch(true);
        properties.setAllowResultHosts(List.of("api.openai.com"));
        assertDoesNotThrow(() -> validator.assertAllowedResultUrl("https://api.openai.com/out.png"));
    }

    @Test
    void assertAllowedResultUrl_shouldRejectUnknownHostWhenEnabled() {
        properties.setAllowResultUrlFetch(true);
        properties.setAllowResultHosts(List.of("api.openai.com"));
        assertThrows(BusinessException.class,
                () -> validator.assertAllowedResultUrl("https://evil.example.com/out.png"));
    }
}
